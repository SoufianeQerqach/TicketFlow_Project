package com.ticketflow.bookingservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Booking creation payload (FR-007). */
public record BookingRequest(
        @NotNull Long eventId,
        @NotNull @Positive Long customerId,
        @Size(max = 80) String ticketCategory,
        @Min(1) @Max(10) int quantity) {

    public BookingRequest(Long eventId, Long customerId, int quantity) {
        this(eventId, customerId, null, quantity);
    }
}
