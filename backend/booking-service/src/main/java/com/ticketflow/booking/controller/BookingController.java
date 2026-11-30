package com.ticketflow.booking.controller;

import com.ticketflow.booking.redis.RedisSeatLockService;
import com.ticketflow.booking.saga.SagaCoordinatorService;
import com.ticketflow.booking.service.BookingService;
import com.ticketflow.booking.service.SeatEventBroadcastService;
import com.ticketflow.booking.service.SegmentTreeAllocationService;
import com.ticketflow.common.dto.*;
import com.ticketflow.common.enums.SeatStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class BookingController {

    private final BookingService bookingService;
    private final RedisSeatLockService redisSeatLockService;
    private final SegmentTreeAllocationService segmentTreeAllocationService;
    private final SagaCoordinatorService sagaCoordinatorService;
    private final SeatEventBroadcastService seatEventBroadcastService;

    @GetMapping("/shows/{showId}/seats")
    public ResponseEntity<ApiResponse<List<SeatDto>>> getShowSeats(
            @PathVariable Long showId,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) String userId) {
        String effectiveUserId = headerUserId != null ? headerUserId : userId;
        List<SeatDto> seats = bookingService.getShowSeatsWithRealtimeStatus(showId, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(seats, "Seats retrieved successfully"));
    }

    @GetMapping(value = "/shows/{showId}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamShowSeats(@PathVariable Long showId) {
        return seatEventBroadcastService.subscribe(showId);
    }

    @GetMapping("/shows/{showId}/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getShowOccupancySummary(@PathVariable Long showId) {
        return ResponseEntity.ok(ApiResponse.success(
                bookingService.getShowOccupancySummary(showId),
                "Show occupancy summary retrieved"
        ));
    }

    @PostMapping("/lock-seats")
    public ResponseEntity<ApiResponse<SeatLockResponse>> lockSeats(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody SeatLockRequest request) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            request.setUserId(headerUserId);
        }
        SeatLockResponse response = redisSeatLockService.lockSeats(request);
        if (response.isLocked()) {
            seatEventBroadcastService.broadcastSeatUpdate(
                    request.getShowId(), request.getSeatIds(), SeatStatus.LOCKED, request.getUserId());
            return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
        } else {
            return ResponseEntity.status(409).body(ApiResponse.failure(response.getMessage()));
        }
    }

    @PostMapping("/unlock-seats")
    public ResponseEntity<ApiResponse<Boolean>> unlockSeats(
            @RequestParam Long showId,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) String userId,
            @RequestBody List<Long> seatIds) {
        String effectiveUserId = headerUserId != null ? headerUserId : userId;
        boolean released = redisSeatLockService.unlockSeats(showId, effectiveUserId, seatIds);
        if (released) {
            seatEventBroadcastService.broadcastSeatUpdate(showId, seatIds, SeatStatus.AVAILABLE, null);
        }
        return ResponseEntity.ok(ApiResponse.success(released, "Seats unlocked successfully"));
    }

    @PostMapping("/auto-allocate")
    public ResponseEntity<ApiResponse<ContiguousSeatResponse>> autoAllocateContiguousSeats(
            @RequestBody ContiguousSeatRequest request) {
        ContiguousSeatResponse response = segmentTreeAllocationService.allocateContiguousSeats(request);
        if (response.isFound()) {
            return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
        } else {
            return ResponseEntity.status(404).body(ApiResponse.failure(response.getMessage()));
        }
    }

    @PostMapping("/initiate")
    public ResponseEntity<ApiResponse<BookingResponse>> initiateBooking(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody BookingRequest request) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            request.setUserId(headerUserId);
        }
        BookingResponse response = sagaCoordinatorService.initiateBookingSaga(request);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }

    @PostMapping("/{bookingId}/confirm")
    public ResponseEntity<ApiResponse<BookingResponse>> confirmBooking(
            @PathVariable String bookingId,
            @RequestParam(defaultValue = "TX-MOCK-SUCCESS") String transactionId) {
        BookingResponse response = sagaCoordinatorService.completeBookingSaga(bookingId, transactionId);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<ApiResponse<BookingResponse>> cancelBooking(
            @PathVariable String bookingId,
            @RequestParam(defaultValue = "User cancelled or payment failed") String reason) {
        BookingResponse response = sagaCoordinatorService.compensateBookingSaga(bookingId, reason);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }

    @PostMapping("/verify-ticket")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyTicket(
            @RequestParam(required = false) String qrPayload,
            @RequestParam(required = false) String bookingReference) {
        Map<String, Object> result = bookingService.verifyTicket(qrPayload, bookingReference);
        boolean isValid = Boolean.TRUE.equals(result.get("valid"));
        if (isValid) {
            return ResponseEntity.ok(ApiResponse.success(result, String.valueOf(result.get("message"))));
        }
        return ResponseEntity.status(400).body(ApiResponse.<Map<String, Object>>builder()
                .success(false)
                .data(result)
                .message(String.valueOf(result.get("message")))
                .build());
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<ApiResponse<BookingResponse>> getBookingById(@PathVariable String bookingId) {
        return bookingService.getBookingById(bookingId)
                .map(b -> ResponseEntity.ok(ApiResponse.success(b, "Booking found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Booking not found: " + bookingId)));
    }

    @GetMapping("/reference/{bookingRef}")
    public ResponseEntity<ApiResponse<BookingResponse>> getBookingByReference(@PathVariable String bookingRef) {
        return bookingService.getBookingByReference(bookingRef)
                .map(b -> ResponseEntity.ok(ApiResponse.success(b, "Booking found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Booking not found: " + bookingRef)));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> getUserBookings(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable String userId) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank()) ? headerUserId : userId;
        List<BookingResponse> bookings = bookingService.getUserBookings(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(bookings, "User bookings retrieved"));
    }
}
