package com.ticketflow.booking.service;

import com.ticketflow.booking.mapper.BookingMapper;
import com.ticketflow.booking.model.Booking;
import com.ticketflow.booking.model.Seat;
import com.ticketflow.booking.redis.RedisSeatLockService;
import com.ticketflow.booking.repository.BookingRepository;
import com.ticketflow.booking.repository.SeatRepository;
import com.ticketflow.common.dto.BookingResponse;
import com.ticketflow.common.dto.SeatDto;
import com.ticketflow.common.enums.BookingStatus;
import com.ticketflow.common.enums.SeatStatus;
import com.ticketflow.common.enums.SeatTier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    /**
     * Retrieves all seats for a show with real-time status (merging DB state with
     * Redis live locks).
     */
    public List<SeatDto> getShowSeatsWithRealtimeStatus(Long showId, String currentUserId) {
        List<Seat> seats = seatRepository.findByShowIdOrderByRowNameAscColIndexAsc(showId);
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
                    .colIndex(seat.getColIndex())
                    .tier(seat.getTier())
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
     * Seeds realistic cinema hall seat layout (Rows A to H, 12 seats each, tiered pricing).
     */
    @Transactional
    public List<Seat> initializeDefaultShowSeats(Long showId) {
        log.info("Initializing seat layout for show: {}", showId);
        List<Seat> list = new ArrayList<>();
        String[] rows = {"A", "B", "C", "D", "E", "F", "G", "H"};

        for (String r : rows) {
            SeatTier tier;
            BigDecimal price;

            // Tier mapping: A-B = SILVER, C-F = GOLD, G-H = PLATINUM
            if (r.equals("A") || r.equals("B")) {
                tier = SeatTier.SILVER;
                price = new BigDecimal("220.00");
            } else if (r.equals("C") || r.equals("D") || r.equals("E") || r.equals("F")) {
                tier = SeatTier.GOLD;
                price = new BigDecimal("350.00");
            } else {
                tier = SeatTier.PLATINUM;
                price = new BigDecimal("490.00");
            }

            for (int c = 1; c <= 12; c++) {
                list.add(Seat.builder()
                        .showId(showId)
                        .rowName(r)
                        .colIndex(c)
                        .seatNumber(r + c)
                        .tier(tier)
                        .price(price)
                        .status(SeatStatus.AVAILABLE)
                        .build());
            }
        }
        return seatRepository.saveAll(list);
    }
}
