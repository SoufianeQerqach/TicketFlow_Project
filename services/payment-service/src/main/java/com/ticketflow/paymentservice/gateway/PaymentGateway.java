package com.ticketflow.paymentservice.gateway;

import com.ticketflow.paymentservice.entities.PaymentAttempt;

/**
 * Adapter port towards a payment provider (FR-009). TicketFlow never handles card numbers:
 * a real provider adapter would redirect the customer and answer through verified webhooks.
 */
public interface PaymentGateway {

    String providerName();

    GatewayResult charge(PaymentAttempt attempt, SimulationScenario scenario);

    enum Outcome { APPROVED, DECLINED, CANCELLED }

    record GatewayResult(Outcome outcome, String reason) {
    }
}
