package com.ticketflow.payment.mapper;

import com.ticketflow.common.dto.PaymentResponse;
import com.ticketflow.common.dto.RefundResponse;
import com.ticketflow.payment.model.PaymentTransaction;
import com.ticketflow.payment.model.RefundLog;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toPaymentResponse(PaymentTransaction tx) {
        if (tx == null) return null;
        return PaymentResponse.builder()
                .transactionId(tx.getTransactionId())
                .bookingId(tx.getBookingId())
                .amount(tx.getAmount())
                .status(tx.getStatus())
                .provider(tx.getProvider())
                .gatewayReference(tx.getGatewayReference())
                .failureReason(tx.getFailureReason())
                .refundReference(tx.getRefundReference())
                .refundedAmount(tx.getRefundedAmount())
                .timestamp(tx.getCreatedAt())
                .build();
    }

    public RefundResponse toRefundResponse(RefundLog log) {
        if (log == null) return null;
        return RefundResponse.builder()
                .refundId(log.getRefundId())
                .transactionId(log.getTransactionId())
                .bookingId(log.getBookingId())
                .refundAmount(log.getRefundAmount())
                .refundReference(log.getRefundReference())
                .status(log.getStatus())
                .reason(log.getReason())
                .timestamp(log.getCreatedAt())
                .build();
    }
}
