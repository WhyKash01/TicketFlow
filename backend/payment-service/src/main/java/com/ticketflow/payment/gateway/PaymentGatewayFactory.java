package com.ticketflow.payment.gateway;

import com.ticketflow.common.enums.PaymentProvider;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class PaymentGatewayFactory {

    private final Map<PaymentProvider, PaymentGatewayStrategy> strategies = new EnumMap<>(PaymentProvider.class);

    public PaymentGatewayFactory(List<PaymentGatewayStrategy> strategyList) {
        for (PaymentGatewayStrategy strategy : strategyList) {
            strategies.put(strategy.supports(), strategy);
        }
    }

    public PaymentGatewayStrategy getStrategy(PaymentProvider provider) {
        PaymentProvider effective = (provider != null) ? provider : PaymentProvider.MOCK;
        PaymentGatewayStrategy strategy = strategies.get(effective);
        if (strategy == null) {
            strategy = strategies.get(PaymentProvider.MOCK);
        }
        if (strategy == null) {
            throw new IllegalStateException("No PaymentGatewayStrategy registered for provider: " + effective);
        }
        return strategy;
    }
}
