package com.ticketflow.ticketservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The part of a booking event that ticket-service needs. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingEnvelope(String eventId, String eventType, String correlationId, Payload payload) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payload(Long bookingId, Long eventId, String eventTitle, Long customerId,
                          String customerSub, String ticketCategory, int quantity, String status) {
    }
}
