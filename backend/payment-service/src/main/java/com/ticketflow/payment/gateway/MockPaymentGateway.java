package com.ticketflow.payment.gateway;

import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.payment.model.PaymentTransaction;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGatewayStrategy {

    @Override
    public PaymentProvider supports() {
        return PaymentProvider.MOCK;
    }

    @Override
    public PaymentGatewayResult charge(PaymentRequest request) {
        if (request.isSimulateFailure()) {
            return PaymentGatewayResult.builder()
                    .success(false)
                    .referenceId("MOCK-FAIL-" + System.currentTimeMillis())
                    .failureReason("Simulated bank payment decline (Saga compensation test)")
                    .build();
        }
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("MOCK-GW-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .build();
    }

    @Override
    public PaymentGatewayResult refund(PaymentTransaction transaction, BigDecimal amount, String reason) {
        return PaymentGatewayResult.builder()
                .success(true)
                .referenceId("REF-MOCK-" + System.currentTimeMillis())
                .build();
    }
}
