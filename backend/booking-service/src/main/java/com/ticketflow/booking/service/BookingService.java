package com.ticketflow.booking.service;

import com.ticketflow.booking.mapper.BookingMapper;
import com.ticketflow.booking.model.Booking;
import com.ticketflow.booking.model.Seat;
import com.ticketflow.booking.redis.RedisSeatLockService;
import com.ticketflow.booking.repository.BookingRepository;
import com.ticketflow.booking.repository.SeatRepository;
import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.BookingResponse;
import com.ticketflow.common.dto.ScreenSeatDto;
import com.ticketflow.common.dto.SeatDto;
import com.ticketflow.common.dto.ShowDto;
import com.ticketflow.common.dto.ShowPriceTierDto;
import com.ticketflow.common.enums.BookingStatus;
import com.ticketflow.common.enums.SeatStatus;
import com.ticketflow.common.enums.SeatTier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;
    private final RedisSeatLockService redisSeatLockService;
    private final BookingMapper bookingMapper;
    private final RestTemplate restTemplate;

    @Value("${ticketflow.catalog-service.url:http://localhost:8081}")
    private String catalogServiceUrl;

    /**
     * Retrieves all seats for a show with real-time status (merging DB state with
     * Redis live locks).
     */
    public List<SeatDto> getShowSeatsWithRealtimeStatus(Long showId, String currentUserId) {
        List<Seat> seats = seatRepository.findByShowIdOrderByRowOrderAscColIndexAsc(showId);
        if (seats.isEmpty()) {
            seats = initializeDefaultShowSeats(showId);
        }

        return seats.stream().map(seat -> {
            SeatStatus effectiveStatus = seat.getStatus();
            String lockedBy = null;
            Long lockExpiresAtEpochMs = null;

            if (effectiveStatus == SeatStatus.AVAILABLE) {
                if (redisSeatLockService.isSeatLocked(showId, seat.getId())) {
                    effectiveStatus = SeatStatus.LOCKED;
                    lockedBy = redisSeatLockService.getSeatLockOwner(showId, seat.getId());
                    Long ttlSeconds = redisSeatLockService.getSeatLockTtlSeconds(showId, seat.getId());
                    if (ttlSeconds != null && ttlSeconds > 0) {
                        lockExpiresAtEpochMs = System.currentTimeMillis() + (ttlSeconds * 1000);
                    }
                }
            }

            return SeatDto.builder()
                    .id(seat.getId())
                    .showId(seat.getShowId())
                    .seatNumber(seat.getSeatNumber())
                    .rowName(seat.getRowName())
                    .rowOrder(seat.getRowOrder())
                    .colIndex(seat.getColIndex())
                    .tier(seat.getTier())
                    .tierLabel(seat.getTierLabel())
                    .seatWidth(seat.getSeatWidth())
                    .levelName(seat.getLevelName())
                    .hasWalkwayAfter(seat.getHasWalkwayAfter())
                    .isAccessible(seat.getIsAccessible())
                    .price(seat.getPrice())
                    .status(effectiveStatus)
                    .lockedByUserId(lockedBy)
                    .lockExpiresAtEpochMs(lockExpiresAtEpochMs)
                    .build();
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getUserBookings(String userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(b -> bookingMapper.toResponse(b, "Booking fetched"))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<BookingResponse> getBookingById(String bookingId) {
        return bookingRepository.findById(bookingId)
                .map(b -> bookingMapper.toResponse(b, "Booking found"));
    }

    @Transactional(readOnly = true)
    public Optional<BookingResponse> getBookingByReference(String bookingRef) {
        return bookingRepository.findByBookingReference(bookingRef)
                .map(b -> bookingMapper.toResponse(b, "Booking found"));
    }

    /**
     * Gate QR scanner verification for cinema staff.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> verifyTicket(String qrPayload, String bookingReference) {
        String effectiveRef = bookingReference;
        if ((effectiveRef == null || effectiveRef.isBlank()) && qrPayload != null && qrPayload.contains("REF:")) {
            for (String part : qrPayload.split("\\|")) {
                if (part.startsWith("REF:")) {
                    effectiveRef = part.substring(4);
                    break;
                }
            }
        }

        if (effectiveRef == null || effectiveRef.isBlank()) {
            return Map.of("valid", false, "message", "Provide a valid qrPayload or bookingReference.");
        }

        Optional<Booking> bookingOpt = bookingRepository.findByBookingReference(effectiveRef);
        if (bookingOpt.isEmpty()) {
            return Map.of("valid", false, "bookingReference", effectiveRef, "message", "Ticket not found.");
        }

        Booking b = bookingOpt.get();
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            return Map.of(
                    "valid", false,
                    "bookingReference", b.getBookingReference(),
                    "status", b.getStatus().name(),
                    "message", "Ticket is not valid (current status: " + b.getStatus() + ")."
            );
        }

        if (qrPayload != null && !qrPayload.isBlank() && b.getQrCodePayload() != null
                && !b.getQrCodePayload().equals(qrPayload)) {
            return Map.of(
                    "valid", false,
                    "bookingReference", b.getBookingReference(),
                    "message", "QR payload signature mismatch."
            );
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("bookingId", b.getBookingId());
        result.put("bookingReference", b.getBookingReference());
        result.put("showId", b.getShowId());
        result.put("movieTitle", b.getMovieTitle());
        result.put("theatreName", b.getTheatreName());
        result.put("screenName", b.getScreenName());
        result.put("showTime", b.getShowTime());
        result.put("seatNumbers", b.getSeatNumbers());
        result.put("status", b.getStatus().name());
        result.put("message", "Valid ticket. Entry permitted.");
        return result;
    }

    /**
     * Returns live seat occupancy summary (available, locked, booked) for a show.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getShowOccupancySummary(Long showId) {
        List<SeatDto> seats = getShowSeatsWithRealtimeStatus(showId, null);
        long total = seats.size();
        long booked = seats.stream().filter(s -> s.getStatus() == SeatStatus.BOOKED).count();
        long locked = seats.stream().filter(s -> s.getStatus() == SeatStatus.LOCKED).count();
        long available = seats.stream().filter(s -> s.getStatus() == SeatStatus.AVAILABLE).count();
        double occupancyPercent = total > 0 ? Math.round((booked * 10000.0) / total) / 100.0 : 0.0;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("showId", showId);
        summary.put("totalSeats", total);
        summary.put("availableSeats", available);
        summary.put("lockedSeats", locked);
        summary.put("bookedSeats", booked);
        summary.put("occupancyPercent", occupancyPercent);
        return summary;
    }

    /**
     * Initializes show seats from catalog-service's ScreenSeat template and ShowPriceTiers,
     * falling back to a default 8x12 layout if catalog-service is unavailable.
     */
    @Transactional
    public List<Seat> initializeDefaultShowSeats(Long showId) {
        log.info("Initializing seat layout for show: {}", showId);
        try {
            ResponseEntity<ApiResponse<ShowDto>> showResp = restTemplate.exchange(
                    catalogServiceUrl + "/api/catalog/shows/" + showId,
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {}
            );
            ShowDto show = showResp.getBody() != null ? showResp.getBody().getData() : null;
            if (show != null && show.getScreenId() != null) {
                ResponseEntity<ApiResponse<List<ScreenSeatDto>>> seatsResp = restTemplate.exchange(
                        catalogServiceUrl + "/api/catalog/theatres/screens/" + show.getScreenId() + "/seats",
                        HttpMethod.GET,
                        null,
                        new ParameterizedTypeReference<>() {}
                );
                List<ScreenSeatDto> templateSeats = seatsResp.getBody() != null ? seatsResp.getBody().getData() : null;
                if (templateSeats != null && !templateSeats.isEmpty()) {
                    Map<SeatTier, BigDecimal> tierPrices = new EnumMap<>(SeatTier.class);
                    if (show.getPriceTiers() != null) {
                        for (ShowPriceTierDto pt : show.getPriceTiers()) {
                            if (pt.getTier() != null && pt.getPrice() != null) {
                                tierPrices.put(pt.getTier(), pt.getPrice());
                            }
                        }
                    }
                    BigDecimal base = show.getBasePrice() != null ? show.getBasePrice() : new BigDecimal("250.00");
                    tierPrices.putIfAbsent(SeatTier.SILVER, base);
                    tierPrices.putIfAbsent(SeatTier.GOLD, base.multiply(new BigDecimal("1.4")));
                    tierPrices.putIfAbsent(SeatTier.PLATINUM, base.multiply(new BigDecimal("1.9")));
                    tierPrices.putIfAbsent(SeatTier.VIP, base.multiply(new BigDecimal("2.5")));

                    List<Seat> initialized = templateSeats.stream().map(ts -> {
                        SeatTier tier = ts.getDefaultTier() != null ? ts.getDefaultTier() : SeatTier.SILVER;
                        return Seat.builder()
                                .showId(showId)
                                .seatNumber(ts.getSeatNumber())
                                .rowName(ts.getRowName())
                                .rowOrder(ts.getRowOrder() != null ? ts.getRowOrder() : 1)
                                .colIndex(ts.getColIndex())
                                .tier(tier)
                                .tierLabel(ts.getTierLabel())
                                .seatWidth(ts.getSeatWidth() != null ? ts.getSeatWidth() : 1.0)
                                .levelName(ts.getLevelName() != null ? ts.getLevelName() : "Main")
                                .hasWalkwayAfter(Boolean.TRUE.equals(ts.getHasWalkwayAfter()))
                                .isAccessible(Boolean.TRUE.equals(ts.getIsAccessible()))
                                .price(tierPrices.getOrDefault(tier, base))
                                .status(SeatStatus.AVAILABLE)
                                .build();
                    }).collect(Collectors.toList());

                    log.info("Initialized {} seats for show {} from screen {} template",
                            initialized.size(), showId, show.getScreenId());
                    return seatRepository.saveAll(initialized);
                }
            }
        } catch (Exception e) {
            log.warn("Could not fetch screen template from catalog-service for show {} ({}); falling back to default 8x12 layout",
                    showId, e.getMessage());
        }

        List<Seat> list = new ArrayList<>();
        String[] rows = {"A", "B", "C", "D", "E", "F", "G", "H"};

        for (int idx = 0; idx < rows.length; idx++) {
            String r = rows[idx];
            SeatTier tier;
            String tierLabel;
            BigDecimal price;

            if (idx < 2) {
                tier = SeatTier.SILVER;
                tierLabel = "Classic";
                price = new BigDecimal("220.00");
            } else if (idx < 6) {
                tier = SeatTier.GOLD;
                tierLabel = "Prime";
                price = new BigDecimal("350.00");
            } else {
                tier = SeatTier.PLATINUM;
                tierLabel = "Recliner";
                price = new BigDecimal("490.00");
            }

            for (int c = 1; c <= 12; c++) {
                list.add(Seat.builder()
                        .showId(showId)
                        .rowName(r)
                        .rowOrder(idx + 1)
                        .colIndex(c)
                        .seatNumber(r + c)
                        .tier(tier)
                        .tierLabel(tierLabel)
                        .seatWidth(tier == SeatTier.PLATINUM ? 1.5 : 1.0)
                        .levelName("Main")
                        .hasWalkwayAfter(false)
                        .isAccessible(idx == 0 && (c == 1 || c == 12))
                        .price(price)
                        .status(SeatStatus.AVAILABLE)
                        .build());
            }
        }
        return seatRepository.saveAll(list);
    }
}
