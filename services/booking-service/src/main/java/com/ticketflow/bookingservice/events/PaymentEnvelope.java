package com.ticketflow.bookingservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The part of a payment event that booking-service needs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentEnvelope(String eventId, String eventType, String correlationId, Payload payload) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payload(Long paymentId, Long bookingId, String status) {
    }
}
