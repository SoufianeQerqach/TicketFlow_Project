package com.ticketflow.notificationservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/**
 * Union of the fields the notification templates need, across booking, payment and ticket events.
 * Unknown fields are ignored so producers can evolve their schema.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SourceEnvelope(String eventId, String eventType, String correlationId, Payload payload) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payload(Long bookingId, Long customerId, String eventTitle, Integer quantity,
                          BigDecimal totalPrice, BigDecimal amount, Integer ticketCount, String reason) {
    }
}
