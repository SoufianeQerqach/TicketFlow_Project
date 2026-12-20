package com.ticketflow.paymentservice.gateway;

import com.ticketflow.paymentservice.entities.PaymentAttempt;
import org.springframework.stereotype.Component;

/** Deterministic demo provider: the scenario is chosen by the caller (success, failure, cancel). */
@Component
public class SimulatedPaymentGateway implements PaymentGateway {

    public static final String PROVIDER = "SIMULATED";

    @Override
    public String providerName() {
        return PROVIDER;
    }

    @Override
    public GatewayResult charge(PaymentAttempt attempt, SimulationScenario scenario) {
        return switch (scenario) {
            case SUCCESS -> new GatewayResult(Outcome.APPROVED, null);
            case FAILURE -> new GatewayResult(Outcome.DECLINED, "DECLINED_BY_SIMULATED_PROVIDER");
            case CANCEL -> new GatewayResult(Outcome.CANCELLED, "CANCELLED_BY_USER");
        };
    }
}
