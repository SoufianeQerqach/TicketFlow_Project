package com.ticketflow.bookingservice.events;

import java.math.BigDecimal;
import java.time.Instant;

public record BookingEvent(
        Long bookingId,
        Long eventId,
        String eventTitle,
        Long customerId,
        String customerSub,
        String ticketCategory,
        int quantity,
        BigDecimal totalPrice,
        String status,
        Instant expiresAt,
        Instant timestamp
) {}
