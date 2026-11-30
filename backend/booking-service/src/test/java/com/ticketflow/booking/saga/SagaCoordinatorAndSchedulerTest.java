package com.ticketflow.booking.saga;

import com.ticketflow.booking.mapper.BookingMapper;
import com.ticketflow.booking.messaging.BookingEventPublisher;
import com.ticketflow.booking.model.Booking;
import com.ticketflow.booking.model.Seat;
import com.ticketflow.booking.redis.RedisSeatLockService;
import com.ticketflow.booking.repository.BookingRepository;
import com.ticketflow.booking.repository.SeatRepository;
import com.ticketflow.booking.scheduler.BookingExpirationScheduler;
import com.ticketflow.booking.service.SeatEventBroadcastService;
import com.ticketflow.common.dto.BookingRequest;
import com.ticketflow.common.dto.BookingResponse;
import com.ticketflow.common.enums.BookingStatus;
import com.ticketflow.common.enums.SeatStatus;
import com.ticketflow.common.enums.SeatTier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SagaCoordinatorAndSchedulerTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private SeatRepository seatRepository;
    @Mock private RedisSeatLockService redisSeatLockService;
    @Mock private BookingEventPublisher eventPublisher;
    @Mock private SeatEventBroadcastService seatEventBroadcastService;

    private SagaCoordinatorService sagaCoordinatorService;
    private BookingExpirationScheduler expirationScheduler;

    @BeforeEach
    void setUp() {
        sagaCoordinatorService = new SagaCoordinatorService(
                bookingRepository,
                seatRepository,
                redisSeatLockService,
                eventPublisher,
                new BookingMapper(),
                seatEventBroadcastService
        );
        expirationScheduler = new BookingExpirationScheduler(bookingRepository, sagaCoordinatorService);
    }

    @Test
    @DisplayName("initiateBookingSaga succeeds with itemized pricing when caller holds Redis lock")
    void testInitiateBookingSagaSuccess() {
        Seat s1 = Seat.builder().id(1L).showId(10L).seatNumber("C1").rowName("C").colIndex(1).tier(SeatTier.GOLD).price(new BigDecimal("350.00")).status(SeatStatus.AVAILABLE).build();
        Seat s2 = Seat.builder().id(2L).showId(10L).seatNumber("C2").rowName("C").colIndex(2).tier(SeatTier.GOLD).price(new BigDecimal("350.00")).status(SeatStatus.AVAILABLE).build();

        when(seatRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(s1, s2));
        when(redisSeatLockService.getSeatLockOwner(10L, 1L)).thenReturn("user-1");
        when(redisSeatLockService.getSeatLockOwner(10L, 2L)).thenReturn("user-1");
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse resp = sagaCoordinatorService.initiateBookingSaga(BookingRequest.builder()
                .userId("user-1")
                .userEmail("u1@ticketflow.com")
                .showId(10L)
                .movieTitle("Dune: Part Two")
                .theatreName("PVR IMAX")
                .screenName("Audi 1")
                .showTime("19:00")
                .seatIds(List.of(1L, 2L))
                .build());

        assertThat(resp.getStatus()).isEqualTo(BookingStatus.PAYMENT_PENDING);
        assertThat(resp.getItems()).hasSize(2);
        assertThat(resp.getBasePrice()).isEqualByComparingTo("700.00");
        assertThat(resp.getTotalAmount()).isGreaterThan(new BigDecimal("700.00"));
        verify(eventPublisher).publishBookingCreated(any());
    }

    @Test
    @DisplayName("initiateBookingSaga rejects seats already BOOKED")
    void testInitiateBookingRejectsBookedSeat() {
        Seat booked = Seat.builder().id(1L).showId(10L).seatNumber("C1").status(SeatStatus.BOOKED).build();
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(booked));

        assertThatThrownBy(() -> sagaCoordinatorService.initiateBookingSaga(BookingRequest.builder()
                .userId("user-1")
                .showId(10L)
                .seatIds(List.of(1L))
                .build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOKED");
    }

    @Test
    @DisplayName("initiateBookingSaga rejects seats locked in Redis by another user")
    void testInitiateBookingRejectsSeatLockedByAnotherUser() {
        Seat seat = Seat.builder().id(1L).showId(10L).seatNumber("C1").status(SeatStatus.AVAILABLE).build();
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(seat));
        when(redisSeatLockService.getSeatLockOwner(10L, 1L)).thenReturn("other-user");

        assertThatThrownBy(() -> sagaCoordinatorService.initiateBookingSaga(BookingRequest.builder()
                .userId("user-1")
                .showId(10L)
                .seatIds(List.of(1L))
                .build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("locked by another user");
    }

    @Test
    @DisplayName("completeBookingSaga marks seats BOOKED, generates QR, unlocks Redis, and broadcasts SSE")
    void testCompleteBookingSaga() {
        Seat seat = Seat.builder().id(1L).showId(10L).seatNumber("C1").status(SeatStatus.AVAILABLE).build();
        Booking booking = Booking.builder()
                .bookingId("b-1")
                .bookingReference("TF-1234-ABCD")
                .userId("user-1")
                .showId(10L)
                .seatIds(List.of(1L))
                .seatNumbers(List.of("C1"))
                .totalAmount(new BigDecimal("390.00"))
                .status(BookingStatus.PAYMENT_PENDING)
                .build();

        when(bookingRepository.findById("b-1")).thenReturn(Optional.of(booking));
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(seat));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse resp = sagaCoordinatorService.completeBookingSaga("b-1", "TX-999");

        assertThat(resp.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(resp.getQrCodePayload()).contains("TF-1234-ABCD").contains("TX-999");
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.BOOKED);
        verify(redisSeatLockService).unlockSeats(10L, "user-1", List.of(1L));
        verify(seatEventBroadcastService).broadcastSeatUpdate(10L, List.of(1L), SeatStatus.BOOKED, "user-1");
        verify(eventPublisher).publishBookingConfirmed(any());
    }

    @Test
    @DisplayName("BookingExpirationScheduler expires stale PAYMENT_PENDING bookings and unlocks seats")
    void testSweepExpiredBookings() {
        Booking stale = Booking.builder()
                .bookingId("b-stale")
                .bookingReference("TF-0001-EXP")
                .userId("user-1")
                .showId(10L)
                .seatIds(List.of(5L))
                .status(BookingStatus.PAYMENT_PENDING)
                .expiresAt(LocalDateTime.now().minusMinutes(2))
                .build();

        when(bookingRepository.findByStatusAndExpiresAtBefore(eq(BookingStatus.PAYMENT_PENDING), any(LocalDateTime.class)))
                .thenReturn(List.of(stale));
        when(bookingRepository.findById("b-stale")).thenReturn(Optional.of(stale));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        expirationScheduler.sweepExpiredBookings();

        assertThat(stale.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        verify(redisSeatLockService).unlockSeats(10L, "user-1", List.of(5L));
        verify(seatEventBroadcastService).broadcastSeatUpdate(10L, List.of(5L), SeatStatus.AVAILABLE, null);
        verify(eventPublisher).publishBookingCancelled(any());
    }
}
