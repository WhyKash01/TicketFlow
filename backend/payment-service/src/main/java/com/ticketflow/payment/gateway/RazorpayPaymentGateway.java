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
public class RazorpayPaymentGateway implements PaymentGatewayStrategy {

    @Override
    public PaymentProvider supports() {
        return PaymentProvider.RAZORPAY;
    }

    @Override
    public PaymentGatewayResult charge(PaymentRequest request) {
        log.info("Executing Razorpay order capture for bookingId={}, amount={}", request.getBookingId(), request.getAmount());
        if (request.isSimulateFailure()) {
            return PaymentGatewayResult.builder()
                    .success(false)
                    .referenceId("pay_fail_" + UUID.randomUUID().toString().substring(0, 8))
                    .failureReason("Razorpay payment declined by issuing bank")
                    .build();
        }
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14))
                .build();
    }

    @Override
    public PaymentGatewayResult refund(PaymentTransaction transaction, BigDecimal amount, String reason) {
        log.info("Executing Razorpay refund for tx={}, amount={}", transaction.getTransactionId(), amount);
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("rfnd_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14))
                .build();
    }
}
