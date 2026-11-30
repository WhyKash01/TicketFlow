package com.ticketflow.booking.scheduler;

import com.ticketflow.booking.model.Booking;
import com.ticketflow.booking.repository.BookingRepository;
import com.ticketflow.booking.saga.SagaCoordinatorService;
import com.ticketflow.common.enums.BookingStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Periodically sweeps stale PAYMENT_PENDING bookings whose lock window has elapsed,
 * marks them EXPIRED, and releases any lingering Redis seat locks.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingExpirationScheduler {

    private final BookingRepository bookingRepository;
    private final SagaCoordinatorService sagaCoordinatorService;

    @Scheduled(fixedDelayString = "${ticketflow.booking.expiration-sweep-ms:60000}")
    public void sweepExpiredBookings() {
        List<Booking> staleBookings = bookingRepository.findByStatusAndExpiresAtBefore(
                BookingStatus.PAYMENT_PENDING,
                LocalDateTime.now()
        );

        if (staleBookings.isEmpty()) {
            return;
        }

        log.info("Expiration sweeper found {} stale PAYMENT_PENDING booking(s)", staleBookings.size());
        for (Booking booking : staleBookings) {
            try {
                sagaCoordinatorService.expireBooking(booking.getBookingId());
            } catch (Exception e) {
                log.error("Failed to expire booking {}: {}", booking.getBookingId(), e.getMessage());
            }
        }
    }
}
