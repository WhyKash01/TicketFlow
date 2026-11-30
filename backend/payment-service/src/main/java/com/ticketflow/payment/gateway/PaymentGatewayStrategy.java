package com.ticketflow.payment.gateway;

import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.payment.model.PaymentTransaction;

import java.math.BigDecimal;

public interface PaymentGatewayStrategy {

    PaymentProvider supports();

    PaymentGatewayResult charge(PaymentRequest request);

    PaymentGatewayResult refund(PaymentTransaction transaction, BigDecimal amount, String reason);
}
