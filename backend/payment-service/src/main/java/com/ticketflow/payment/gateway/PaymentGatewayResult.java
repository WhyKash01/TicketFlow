package com.ticketflow.payment.gateway;

import lombok.Builder;

@Builder
public record PaymentGatewayResult(
        boolean success,
        String referenceId,
        String failureReason
) {
}
