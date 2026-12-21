package com.ticketflow.paymentservice.events;

import java.math.BigDecimal;

/** Payload published on payment topics. Contains ids only: no personal data (§7.3). */
public record PaymentEventPayload(
        Long paymentId,
        Long bookingId,
        Long customerId,
        BigDecimal amount,
        String currency,
        String status,
        String reason) {
}
