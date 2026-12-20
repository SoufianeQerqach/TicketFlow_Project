package com.ticketflow.paymentservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/** The part of a booking event that payment-service needs (its own view of the contract). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingEnvelope(String eventId, String eventType, String correlationId, Payload payload) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payload(Long bookingId, Long customerId, BigDecimal totalPrice, String status) {
    }
}
