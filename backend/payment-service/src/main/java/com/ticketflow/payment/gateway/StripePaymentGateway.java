package com.ticketflow.payment.gateway;

import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.payment.model.PaymentTransaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@Slf4j
public class StripePaymentGateway implements PaymentGatewayStrategy {

    @Override
    public PaymentProvider supports() {
        return PaymentProvider.STRIPE;
    }

    @Override
    public PaymentGatewayResult charge(PaymentRequest request) {
        log.info("Executing Stripe PaymentIntent for bookingId={}, amount={}", request.getBookingId(), request.getAmount());
        if (request.isSimulateFailure()) {
            return PaymentGatewayResult.builder()
                    .success(false)
                    .referenceId("pi_fail_" + UUID.randomUUID().toString().substring(0, 8))
                    .failureReason("Stripe card_declined")
                    .build();
        }
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("pi_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16))
                .build();
    }

    @Override
    public PaymentGatewayResult refund(PaymentTransaction transaction, BigDecimal amount, String reason) {
        log.info("Executing Stripe Refund for tx={}, amount={}", transaction.getTransactionId(), amount);
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("re_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16))
                .build();
    }
}
