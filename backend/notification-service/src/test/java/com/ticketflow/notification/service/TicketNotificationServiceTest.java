package com.ticketflow.notification.service;

import com.ticketflow.common.dto.NotificationDto;
import com.ticketflow.common.enums.NotificationChannel;
import com.ticketflow.common.events.BookingCancelledEvent;
import com.ticketflow.common.events.BookingConfirmedEvent;
import com.ticketflow.common.events.PaymentRefundedEvent;
import com.ticketflow.notification.mapper.NotificationMapper;
import com.ticketflow.notification.model.NotificationLog;
import com.ticketflow.notification.repository.NotificationLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketNotificationServiceTest {

    @Mock
    private NotificationLogRepository logRepository;

    private TicketNotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new TicketNotificationService(logRepository, new NotificationMapper());
    }

    @Test
    @DisplayName("sendBookingConfirmation saves EMAIL and SMS logs when phone is present")
    void testSendBookingConfirmationSavesEmailAndSms() {
        when(logRepository.save(any(NotificationLog.class))).thenAnswer(inv -> inv.getArgument(0));

        notificationService.sendBookingConfirmation(BookingConfirmedEvent.builder()
                .bookingId("b-1")
                .bookingReference("TF-1111-AAA")
                .userId("u-1")
                .userEmail("alex@ticketflow.com")
                .userPhone("+919876543210")
                .movieTitle("Dune: Part Two")
                .theatreName("PVR IMAX")
                .screenName("Audi 1")
                .showTime("19:00")
                .seatNumbers(List.of("C1", "C2"))
                .totalAmount(new BigDecimal("780.00"))
                .qrCodePayload("TICKETFLOW|REF:TF-1111-AAA")
                .build());

        ArgumentCaptor<NotificationLog> captor = ArgumentCaptor.forClass(NotificationLog.class);
        verify(logRepository, times(2)).save(captor.capture());

        List<NotificationLog> saved = captor.getAllValues();
        assertThat(saved.get(0).getChannel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(saved.get(0).getTemplateCode()).isEqualTo("TICKET_CONFIRMATION");
        assertThat(saved.get(1).getChannel()).isEqualTo(NotificationChannel.SMS);
        assertThat(saved.get(1).getTemplateCode()).isEqualTo("TICKET_CONFIRMATION_SMS");
    }

    @Test
    @DisplayName("sendBookingCancellation and sendPaymentRefundNotification persist audit logs")
    void testCancellationAndRefundNotifications() {
        when(logRepository.save(any(NotificationLog.class))).thenAnswer(inv -> inv.getArgument(0));

        notificationService.sendBookingCancellation(BookingCancelledEvent.builder()
                .bookingId("b-2")
                .bookingReference("TF-2222-BBB")
                .userId("u-1")
                .userEmail("alex@ticketflow.com")
                .reason("Payment failed")
                .build());

        notificationService.sendPaymentRefundNotification(PaymentRefundedEvent.builder()
                .refundId("ref-1")
                .transactionId("TX-1")
                .bookingId("b-2")
                .userId("u-1")
                .refundedAmount(new BigDecimal("490.00"))
                .reason("Saga compensation")
                .build());

        verify(logRepository, times(2)).save(any(NotificationLog.class));
    }

    @Test
    @DisplayName("markAsRead and markAllAsRead update isRead and readAt")
    void testMarkReadOperations() {
        NotificationLog unread = NotificationLog.builder()
                .id(10L)
                .recipient("alex@ticketflow.com")
                .channel(NotificationChannel.EMAIL)
                .userId("u-1")
                .isRead(false)
                .build();

        when(logRepository.findById(10L)).thenReturn(Optional.of(unread));
        when(logRepository.save(any(NotificationLog.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<NotificationDto> dto = notificationService.markAsRead(10L);
        assertThat(dto).isPresent();
        assertThat(dto.get().getIsRead()).isTrue();
        assertThat(dto.get().getReadAt()).isNotNull();

        NotificationLog unread2 = NotificationLog.builder().id(11L).userId("u-1").isRead(false).build();
        when(logRepository.findByUserIdAndIsReadFalseOrderBySentAtDesc("u-1")).thenReturn(List.of(unread2));

        int count = notificationService.markAllAsRead("u-1");
        assertThat(count).isEqualTo(1);
        assertThat(unread2.getIsRead()).isTrue();
        verify(logRepository).saveAll(List.of(unread2));
    }
}
