package com.ticketflow.booking.controller;

import com.ticketflow.booking.exception.BookingExceptionHandler;
import com.ticketflow.booking.redis.RedisSeatLockService;
import com.ticketflow.booking.saga.SagaCoordinatorService;
import com.ticketflow.booking.service.BookingService;
import com.ticketflow.booking.service.SeatEventBroadcastService;
import com.ticketflow.booking.service.SegmentTreeAllocationService;
import com.ticketflow.common.dto.SeatLockResponse;
import com.ticketflow.common.enums.SeatStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookingController.class)
@Import(BookingExceptionHandler.class)
class BookingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean private BookingService bookingService;
    @MockBean private RedisSeatLockService redisSeatLockService;
    @MockBean private SegmentTreeAllocationService segmentTreeAllocationService;
    @MockBean private SagaCoordinatorService sagaCoordinatorService;
    @MockBean private SeatEventBroadcastService seatEventBroadcastService;

    @Test
    @DisplayName("POST /api/bookings/lock-seats returns 200 and broadcasts SSE when locked")
    void testLockSeatsSuccess() throws Exception {
        when(redisSeatLockService.lockSeats(any())).thenReturn(SeatLockResponse.builder()
                .locked(true)
                .showId(10L)
                .lockedSeatIds(List.of(1L, 2L))
                .message("Locked")
                .build());

        mockMvc.perform(post("/api/bookings/lock-seats")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":10,\"seatIds\":[1,2]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.locked", is(true)));

        verify(seatEventBroadcastService).broadcastSeatUpdate(10L, List.of(1L, 2L), SeatStatus.LOCKED, "user-1");
    }

    @Test
    @DisplayName("POST /api/bookings/lock-seats returns 409 Conflict when seats held by another user")
    void testLockSeatsConflict() throws Exception {
        when(redisSeatLockService.lockSeats(any())).thenReturn(SeatLockResponse.builder()
                .locked(false)
                .message("Seat already locked")
                .build());

        mockMvc.perform(post("/api/bookings/lock-seats")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":10,\"userId\":\"user-2\",\"seatIds\":[1]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("POST /api/bookings/initiate returns 409 Conflict on IllegalStateException via BookingExceptionHandler")
    void testInitiateBookingConflict() throws Exception {
        when(sagaCoordinatorService.initiateBookingSaga(any()))
                .thenThrow(new IllegalStateException("Seat C1 is already BOOKED."));

        mockMvc.perform(post("/api/bookings/initiate")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":10,\"seatIds\":[1]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Seat C1 is already BOOKED.")));
    }

    @Test
    @DisplayName("POST /api/bookings/verify-ticket returns 200 for valid confirmed ticket and 400 for invalid")
    void testVerifyTicket() throws Exception {
        when(bookingService.verifyTicket(null, "TF-1234-ABCD")).thenReturn(Map.of(
                "valid", true,
                "bookingReference", "TF-1234-ABCD",
                "message", "Valid ticket. Entry permitted."
        ));
        when(bookingService.verifyTicket(null, "TF-BAD")).thenReturn(Map.of(
                "valid", false,
                "message", "Ticket not found."
        ));

        mockMvc.perform(post("/api/bookings/verify-ticket").param("bookingReference", "TF-1234-ABCD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.valid", is(true)));

        mockMvc.perform(post("/api/bookings/verify-ticket").param("bookingReference", "TF-BAD"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("GET /api/bookings/shows/{showId}/summary returns occupancy counts")
    void testShowOccupancySummary() throws Exception {
        when(bookingService.getShowOccupancySummary(10L)).thenReturn(Map.of(
                "showId", 10L,
                "totalSeats", 96,
                "bookedSeats", 24,
                "occupancyPercent", 25.0
        ));

        mockMvc.perform(get("/api/bookings/shows/10/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalSeats", is(96)))
                .andExpect(jsonPath("$.data.bookedSeats", is(24)));
    }

    @Test
    @DisplayName("GET /api/bookings/{bookingId} returns 404 when booking missing")
    void testGetBookingNotFound() throws Exception {
        when(bookingService.getBookingById("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/bookings/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)));
    }
}
