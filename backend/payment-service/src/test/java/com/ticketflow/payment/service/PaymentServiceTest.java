package com.ticketflow.payment.service;

import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.dto.PaymentResponse;
import com.ticketflow.common.dto.RefundRequest;
import com.ticketflow.common.dto.RefundResponse;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.common.enums.PaymentStatus;
import com.ticketflow.common.events.BookingCancelledEvent;
import com.ticketflow.payment.gateway.MockPaymentGateway;
import com.ticketflow.payment.gateway.PaymentGatewayFactory;
import com.ticketflow.payment.gateway.RazorpayPaymentGateway;
import com.ticketflow.payment.gateway.StripePaymentGateway;
import com.ticketflow.payment.mapper.PaymentMapper;
import com.ticketflow.payment.messaging.PaymentEventConsumer;
import com.ticketflow.payment.messaging.PaymentEventPublisher;
import com.ticketflow.payment.model.PaymentTransaction;
import com.ticketflow.payment.model.RefundLog;
import com.ticketflow.payment.repository.PaymentRepository;
import com.ticketflow.payment.repository.RefundLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private RefundLogRepository refundLogRepository;
    @Mock private PaymentEventPublisher eventPublisher;
    @Mock private RestTemplate restTemplate;
    @Mock private StringRedisTemplate stringRedisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        PaymentGatewayFactory factory = new PaymentGatewayFactory(List.of(
                new MockPaymentGateway(),
                new RazorpayPaymentGateway(),
                new StripePaymentGateway()
        ));
        paymentService = new PaymentService(
                paymentRepository,
                refundLogRepository,
                eventPublisher,
                restTemplate,
                stringRedisTemplate,
                factory,
                new PaymentMapper()
        );
    }

    @Test
    @DisplayName("Redis idempotency hit returns cached transaction without double-charging")
    void testRedisIdempotencyHit() {
        PaymentTransaction existing = PaymentTransaction.builder()
                .transactionId("TX-CACHED")
                .bookingId("b-1")
                .amount(new BigDecimal("500.00"))
                .status(PaymentStatus.SUCCESS)
                .provider(PaymentProvider.RAZORPAY)
                .build();

        when(valueOperations.get("idempotency:pay:key-1")).thenReturn("TX-CACHED");
        when(paymentRepository.findById("TX-CACHED")).thenReturn(Optional.of(existing));

        PaymentResponse resp = paymentService.processPayment(PaymentRequest.builder()
                .bookingId("b-1")
                .userId("u-1")
                .amount(new BigDecimal("500.00"))
                .idempotencyKey("key-1")
                .provider(PaymentProvider.RAZORPAY)
                .build());

        assertThat(resp.getTransactionId()).isEqualTo("TX-CACHED");
        verify(paymentRepository, never()).save(any());
        verify(eventPublisher, never()).publishPaymentProcessed(any());
    }

    @Test
    @DisplayName("Concurrent duplicate request while IN_PROGRESS throws IllegalStateException")
    void testConcurrentInFlightPaymentRejected() {
        when(valueOperations.get("idempotency:pay:key-inflight")).thenReturn("IN_PROGRESS");
        when(valueOperations.setIfAbsent(eq("idempotency:pay:key-inflight"), eq("IN_PROGRESS"), any(Duration.class)))
                .thenReturn(false);
        when(paymentRepository.findByIdempotencyKey("key-inflight")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.processPayment(PaymentRequest.builder()
                .bookingId("b-2")
                .userId("u-1")
                .amount(new BigDecimal("350.00"))
                .idempotencyKey("key-inflight")
                .build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already in progress");
    }

    @Test
    @DisplayName("processPayment delegates to Stripe strategy, saves transaction, and publishes event")
    void testStripePaymentSuccess() {
        when(valueOperations.get("idempotency:pay:key-stripe")).thenReturn(null);
        when(valueOperations.setIfAbsent(eq("idempotency:pay:key-stripe"), eq("IN_PROGRESS"), any(Duration.class)))
                .thenReturn(true);
        when(paymentRepository.findByIdempotencyKey("key-stripe")).thenReturn(Optional.empty());
        when(paymentRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse resp = paymentService.processPayment(PaymentRequest.builder()
                .bookingId("b-3")
                .userId("u-1")
                .amount(new BigDecimal("700.00"))
                .idempotencyKey("key-stripe")
                .provider(PaymentProvider.STRIPE)
                .build());

        assertThat(resp.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(resp.getProvider()).isEqualTo(PaymentProvider.STRIPE);
        assertThat(resp.getGatewayReference()).startsWith("pi_");
        verify(eventPublisher).publishPaymentProcessed(any());
    }

    @Test
    @DisplayName("Partial and full refunds update refundedAmount and reject over-refund")
    void testPartialAndOverRefund() {
        PaymentTransaction tx = PaymentTransaction.builder()
                .transactionId("TX-1")
                .bookingId("b-10")
                .userId("u-1")
                .amount(new BigDecimal("500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .status(PaymentStatus.SUCCESS)
                .provider(PaymentProvider.RAZORPAY)
                .build();

        when(paymentRepository.findById("TX-1")).thenReturn(Optional.of(tx));
        when(paymentRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundLogRepository.save(any(RefundLog.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Partial refund of 200
        RefundResponse partial = paymentService.processRefund(RefundRequest.builder()
                .transactionId("TX-1")
                .amount(new BigDecimal("200.00"))
                .reason("Partial seat cancellation")
                .build());

        assertThat(partial.getRefundReference()).startsWith("rfnd_");
        assertThat(tx.getRefundedAmount()).isEqualByComparingTo("200.00");
        assertThat(tx.getStatus()).isEqualTo(PaymentStatus.SUCCESS);

        // 2. Over-refund of 400 (total 600 > 500) must fail
        assertThatThrownBy(() -> paymentService.processRefund(RefundRequest.builder()
                .transactionId("TX-1")
                .amount(new BigDecimal("400.00"))
                .reason("Too much")
                .build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds original transaction amount");
    }

    @Test
    @DisplayName("PaymentEventConsumer automatically refunds paid bookings on BookingCancelledEvent")
    void testConsumerAutoRefundOnBookingCancelled() {
        PaymentService mockService = mock(PaymentService.class);
        PaymentEventConsumer consumer = new PaymentEventConsumer(mockService);

        PaymentTransaction paidTx = PaymentTransaction.builder()
                .transactionId("TX-PAID")
                .bookingId("b-cancel")
                .status(PaymentStatus.SUCCESS)
                .build();
        when(mockService.getPaymentByBookingId("b-cancel")).thenReturn(Optional.of(paidTx));

        consumer.handleBookingCancelled(BookingCancelledEvent.builder()
                .bookingId("b-cancel")
                .reason("User cancelled")
                .build());

        verify(mockService).processRefund(argThat(req ->
                "b-cancel".equals(req.getBookingId()) && "TX-PAID".equals(req.getTransactionId())));
    }
}
