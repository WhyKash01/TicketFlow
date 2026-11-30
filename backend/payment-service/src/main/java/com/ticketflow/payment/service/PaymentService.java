package com.ticketflow.payment.service;

import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.dto.PaymentResponse;
import com.ticketflow.common.dto.RefundRequest;
import com.ticketflow.common.dto.RefundResponse;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.common.enums.PaymentStatus;
import com.ticketflow.common.events.PaymentProcessedEvent;
import com.ticketflow.common.events.PaymentRefundedEvent;
import com.ticketflow.payment.gateway.PaymentGatewayFactory;
import com.ticketflow.payment.gateway.PaymentGatewayResult;
import com.ticketflow.payment.gateway.PaymentGatewayStrategy;
import com.ticketflow.payment.mapper.PaymentMapper;
import com.ticketflow.payment.messaging.PaymentEventPublisher;
import com.ticketflow.payment.model.PaymentTransaction;
import com.ticketflow.payment.model.RefundLog;
import com.ticketflow.payment.repository.PaymentRepository;
import com.ticketflow.payment.repository.RefundLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final RefundLogRepository refundLogRepository;
    private final PaymentEventPublisher eventPublisher;
    private final RestTemplate restTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final PaymentGatewayFactory gatewayFactory;
    private final PaymentMapper paymentMapper;

    @Value("${ticketflow.booking-service.url:http://localhost:8082}")
    private String bookingServiceUrl;

    /**
     * SAGA Step 3: Process Payment with Redis Idempotency Protection and Strategy Gateway.
     */
    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        log.info("Processing payment for bookingId: {}, amount: {}, provider: {}",
                request.getBookingId(), request.getAmount(), request.getProvider());

        String idempotencyKey = request.getIdempotencyKey();
        String redisKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? "idempotency:pay:" + idempotencyKey
                : null;

        boolean inFlightLockAcquired = false;

        // 1. Fast Redis Idempotency Check
        if (redisKey != null) {
            Boolean lockAcquired = null;
            try {
                String cachedTxId = stringRedisTemplate.opsForValue().get(redisKey);
                if (cachedTxId != null && !cachedTxId.equals("IN_PROGRESS")) {
                    log.info("Redis Idempotency hit for key: {} -> tx: {}", idempotencyKey, cachedTxId);
                    Optional<PaymentTransaction> cachedTx = paymentRepository.findById(cachedTxId);
                    if (cachedTx.isPresent()) {
                        return paymentMapper.toPaymentResponse(cachedTx.get());
                    }
                }

                // Acquire in-flight lock to guard against simultaneous double-submissions
                lockAcquired = stringRedisTemplate.opsForValue().setIfAbsent(redisKey, "IN_PROGRESS", Duration.ofMinutes(3));
                inFlightLockAcquired = Boolean.TRUE.equals(lockAcquired);
            } catch (Exception e) {
                log.warn("Redis idempotency check warning: {}", e.getMessage());
            }

            if (Boolean.FALSE.equals(lockAcquired)) {
                log.warn("Concurrent duplicate payment detected for key: {}", idempotencyKey);
                Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
                if (existing.isPresent()) {
                    return paymentMapper.toPaymentResponse(existing.get());
                }
                throw new IllegalStateException("Payment is already in progress for this idempotency key.");
            }

            // Database secondary idempotency guard
            Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                log.info("DB Idempotency hit for key: {}", idempotencyKey);
                if (inFlightLockAcquired) {
                    try {
                        stringRedisTemplate.opsForValue().set(redisKey, existing.get().getTransactionId(), Duration.ofHours(24));
                    } catch (Exception ignored) {
                    }
                }
                return paymentMapper.toPaymentResponse(existing.get());
            }
        }

        String transactionId = "TX-" + UUID.randomUUID().toString();
        PaymentProvider provider = request.getProvider() != null ? request.getProvider() : PaymentProvider.MOCK;

        PaymentTransaction saved;
        try {
            // 2. Delegate execution to provider strategy
            PaymentGatewayStrategy strategy = gatewayFactory.getStrategy(provider);
            PaymentGatewayResult gatewayResult = strategy.charge(request);

            boolean isSuccess = gatewayResult.success();
            PaymentStatus finalStatus = isSuccess ? PaymentStatus.SUCCESS : PaymentStatus.FAILED;

            PaymentTransaction transaction = PaymentTransaction.builder()
                    .transactionId(transactionId)
                    .bookingId(request.getBookingId())
                    .userId(request.getUserId())
                    .amount(request.getAmount())
                    .currency(request.getCurrency() != null ? request.getCurrency() : "INR")
                    .paymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : "UPI")
                    .status(finalStatus)
                    .provider(provider)
                    .gatewayReference(gatewayResult.referenceId())
                    .idempotencyKey(idempotencyKey)
                    .failureReason(gatewayResult.failureReason())
                    .refundedAmount(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            saved = paymentRepository.save(transaction);
        } catch (RuntimeException ex) {
            if (inFlightLockAcquired) {
                try {
                    stringRedisTemplate.delete(redisKey);
                    log.info("Released Redis IN_PROGRESS idempotency lock after failure for key: {}", idempotencyKey);
                } catch (Exception cleanupEx) {
                    log.warn("Failed to release Redis idempotency lock: {}", cleanupEx.getMessage());
                }
            }
            throw ex;
        }

        // 3. Cache confirmed transaction in Redis with 24-hour TTL
        if (redisKey != null) {
            try {
                stringRedisTemplate.opsForValue().set(redisKey, saved.getTransactionId(), Duration.ofHours(24));
            } catch (Exception e) {
                log.warn("Failed to store payment key in Redis cache: {}", e.getMessage());
            }
        }

        // 4. Coordinate with Booking Service & publish RabbitMQ event
        notifyBookingServiceAndPublishEvent(saved);

        return paymentMapper.toPaymentResponse(saved);
    }

    /**
     * Reconciles asynchronous payment gateway webhooks with Redis replay deduplication.
     */
    @Transactional
    public Map<String, Object> handleWebhookEvent(
            PaymentProvider provider,
            String eventId,
            String eventType,
            String bookingId,
            String transactionId,
            String gatewayReference,
            String failureReason) {
        String dedupKey = (eventId != null && !eventId.isBlank())
                ? "webhook:" + provider.name().toLowerCase() + ":" + eventId
                : null;

        if (dedupKey != null) {
            try {
                Boolean isNew = stringRedisTemplate.opsForValue().setIfAbsent(dedupKey, "PROCESSED", Duration.ofHours(24));
                if (Boolean.FALSE.equals(isNew)) {
                    log.info("Duplicate webhook ignored: provider={}, eventId={}", provider, eventId);
                    return Map.of("processed", true, "duplicate", true, "eventId", eventId);
                }
            } catch (Exception e) {
                log.warn("Redis webhook dedup warning: {}", e.getMessage());
            }
        }

        Optional<PaymentTransaction> txOpt = (transactionId != null && !transactionId.isBlank())
                ? paymentRepository.findById(transactionId)
                : (bookingId != null && !bookingId.isBlank() ? paymentRepository.findByBookingId(bookingId) : Optional.empty());

        if (txOpt.isEmpty()) {
            log.warn("Webhook received for unknown transaction/booking: tx={}, booking={}", transactionId, bookingId);
            return Map.of("processed", false, "reason", "Transaction not found");
        }

        PaymentTransaction tx = txOpt.get();
        if ("payment.captured".equalsIgnoreCase(eventType) || "payment_intent.succeeded".equalsIgnoreCase(eventType)) {
            if (tx.getStatus() != PaymentStatus.SUCCESS) {
                tx.setStatus(PaymentStatus.SUCCESS);
                if (gatewayReference != null && !gatewayReference.isBlank()) {
                    tx.setGatewayReference(gatewayReference);
                }
                tx.setFailureReason(null);
                PaymentTransaction saved = paymentRepository.save(tx);
                notifyBookingServiceAndPublishEvent(saved);
            }
        } else if ("payment.failed".equalsIgnoreCase(eventType) || "payment_intent.payment_failed".equalsIgnoreCase(eventType)) {
            if (tx.getStatus() != PaymentStatus.FAILED && tx.getStatus() != PaymentStatus.REFUNDED) {
                tx.setStatus(PaymentStatus.FAILED);
                tx.setFailureReason(failureReason != null ? failureReason : "Gateway webhook reported payment failure");
                PaymentTransaction saved = paymentRepository.save(tx);
                notifyBookingServiceAndPublishEvent(saved);
            }
        } else if ("refund.processed".equalsIgnoreCase(eventType)) {
            tx.setStatus(PaymentStatus.REFUNDED);
            if (gatewayReference != null && !gatewayReference.isBlank()) {
                tx.setRefundReference(gatewayReference);
            }
            paymentRepository.save(tx);
        }

        return Map.of(
                "processed", true,
                "duplicate", false,
                "provider", provider.name(),
                "eventType", eventType != null ? eventType : "",
                "transactionId", tx.getTransactionId(),
                "status", tx.getStatus().name()
        );
    }

    private void notifyBookingServiceAndPublishEvent(PaymentTransaction saved) {
        boolean isSuccess = saved.getStatus() == PaymentStatus.SUCCESS;
        try {
            if (isSuccess) {
                String confirmUrl = bookingServiceUrl + "/api/bookings/" + saved.getBookingId()
                        + "/confirm?transactionId=" + saved.getTransactionId();
                restTemplate.postForObject(confirmUrl, null, String.class);
                log.info("Notified booking service of payment success for bookingId: {}", saved.getBookingId());
            } else if (saved.getStatus() == PaymentStatus.FAILED) {
                String cancelUrl = bookingServiceUrl + "/api/bookings/" + saved.getBookingId()
                        + "/cancel?reason=" + saved.getFailureReason();
                restTemplate.postForObject(cancelUrl, null, String.class);
                log.warn("Notified booking service of payment failure / rollback for bookingId: {}", saved.getBookingId());
            }
        } catch (Exception e) {
            log.warn("Could not directly call booking service (is booking service online?): {}", e.getMessage());
        }

        eventPublisher.publishPaymentProcessed(PaymentProcessedEvent.builder()
                .transactionId(saved.getTransactionId())
                .bookingId(saved.getBookingId())
                .userId(saved.getUserId())
                .amount(saved.getAmount())
                .status(saved.getStatus())
                .failureReason(saved.getFailureReason())
                .build());
    }

    /**
     * SAGA Compensating Action: Process refund for cancelled or rollback bookings.
     */
    @Transactional
    public RefundResponse processRefund(RefundRequest request) {
        log.info("Initiating refund for bookingId: {}, txId: {}, amount: {}",
                request.getBookingId(), request.getTransactionId(), request.getAmount());

        String idempotencyKey = request.getIdempotencyKey();
        String redisKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? "idempotency:refund:" + idempotencyKey
                : null;

        // 1. Idempotency Check for Refund
        if (redisKey != null) {
            try {
                String cachedRefundId = stringRedisTemplate.opsForValue().get(redisKey);
                if (cachedRefundId != null) {
                    Optional<RefundLog> cachedLog = refundLogRepository.findById(cachedRefundId);
                    if (cachedLog.isPresent()) {
                        return paymentMapper.toRefundResponse(cachedLog.get());
                    }
                }
            } catch (Exception e) {
                log.warn("Redis refund idempotency warning: {}", e.getMessage());
            }

            Optional<RefundLog> existing = refundLogRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return paymentMapper.toRefundResponse(existing.get());
            }
        }

        // 2. Fetch original transaction
        PaymentTransaction tx;
        if (request.getTransactionId() != null && !request.getTransactionId().isBlank()) {
            tx = paymentRepository.findById(request.getTransactionId())
                    .orElseThrow(() -> new IllegalArgumentException("Payment transaction not found: " + request.getTransactionId()));
        } else if (request.getBookingId() != null && !request.getBookingId().isBlank()) {
            tx = paymentRepository.findByBookingId(request.getBookingId())
                    .orElseThrow(() -> new IllegalArgumentException("No payment transaction found for booking: " + request.getBookingId()));
        } else {
            throw new IllegalArgumentException("Either transactionId or bookingId must be provided for refund.");
        }

        if (tx.getStatus() != PaymentStatus.SUCCESS && tx.getStatus() != PaymentStatus.REFUNDED) {
            throw new IllegalStateException("Cannot refund transaction in status " + tx.getStatus());
        }

        // 3. Amount calculations and validation
        BigDecimal currentRefunded = tx.getRefundedAmount() != null ? tx.getRefundedAmount() : BigDecimal.ZERO;
        BigDecimal requestedAmount = (request.getAmount() != null)
                ? request.getAmount()
                : tx.getAmount().subtract(currentRefunded);

        if (requestedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Refund amount must be greater than zero.");
        }

        BigDecimal newTotalRefunded = currentRefunded.add(requestedAmount);
        if (newTotalRefunded.compareTo(tx.getAmount()) > 0) {
            throw new IllegalArgumentException(String.format("Total refund amount (%.2f) exceeds original transaction amount (%.2f)",
                    newTotalRefunded, tx.getAmount()));
        }

        // 4. Delegate refund execution to provider strategy
        PaymentGatewayStrategy strategy = gatewayFactory.getStrategy(tx.getProvider());
        PaymentGatewayResult refundResult = strategy.refund(tx, requestedAmount, request.getReason());
        String refundRef = refundResult.referenceId();
        String refundId = UUID.randomUUID().toString();

        tx.setRefundedAmount(newTotalRefunded);
        tx.setRefundReference(refundRef);
        tx.setRefundReason(request.getReason());
        if (newTotalRefunded.compareTo(tx.getAmount()) >= 0) {
            tx.setStatus(PaymentStatus.REFUNDED);
        }
        paymentRepository.save(tx);

        // 5. Persist Refund Audit Log
        RefundLog refundLog = RefundLog.builder()
                .refundId(refundId)
                .transactionId(tx.getTransactionId())
                .bookingId(tx.getBookingId())
                .refundAmount(requestedAmount)
                .refundReference(refundRef)
                .reason(request.getReason())
                .idempotencyKey(idempotencyKey)
                .status(refundResult.success() ? "REFUND_SUCCESS" : "REFUND_FAILED")
                .createdAt(LocalDateTime.now())
                .build();
        RefundLog savedLog = refundLogRepository.save(refundLog);

        // 6. Cache in Redis
        if (redisKey != null) {
            try {
                stringRedisTemplate.opsForValue().set(redisKey, savedLog.getRefundId(), Duration.ofHours(24));
            } catch (Exception e) {
                log.warn("Failed to store refund key in Redis: {}", e.getMessage());
            }
        }

        // 7. Publish domain event to RabbitMQ
        eventPublisher.publishPaymentRefunded(PaymentRefundedEvent.builder()
                .refundId(savedLog.getRefundId())
                .transactionId(tx.getTransactionId())
                .bookingId(tx.getBookingId())
                .userId(tx.getUserId())
                .refundedAmount(requestedAmount)
                .reason(request.getReason())
                .build());

        log.info("Saga Compensation: Refund of {} completed for bookingId: {} (ref: {})",
                requestedAmount, tx.getBookingId(), refundRef);

        return paymentMapper.toRefundResponse(savedLog);
    }

    public Optional<PaymentTransaction> getPaymentByBookingId(String bookingId) {
        return paymentRepository.findByBookingId(bookingId);
    }

    @Transactional(readOnly = true)
    public Optional<PaymentResponse> getPaymentResponseById(String transactionId) {
        return paymentRepository.findById(transactionId).map(paymentMapper::toPaymentResponse);
    }

    @Transactional(readOnly = true)
    public Optional<PaymentResponse> getPaymentResponseByBookingId(String bookingId) {
        return paymentRepository.findByBookingId(bookingId).map(paymentMapper::toPaymentResponse);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentResponsesByUserId(String userId) {
        return paymentRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(paymentMapper::toPaymentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundResponsesByTransactionId(String transactionId) {
        return refundLogRepository.findByTransactionIdOrderByCreatedAtDesc(transactionId).stream()
                .map(paymentMapper::toRefundResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundResponsesByBookingId(String bookingId) {
        return refundLogRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .map(paymentMapper::toRefundResponse)
                .toList();
    }
}
