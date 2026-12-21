package com.ticketflow.bookingservice.dto;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record BookingResponse(
        Long id,
        Long eventId,
        String eventTitle,
        Long customerId,
        String ticketCategory,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice,
        BookingStatus status,
        Instant expiresAt,
        Instant confirmedAt,
        Instant createdAt) {

    public static BookingResponse from(Booking b) {
        return new BookingResponse(
                b.getId(),
                b.getEventId(),
                b.getEventTitle(),
                b.getCustomerId(),
                b.getTicketCategory(),
                b.getQuantity(),
                b.getUnitPrice(),
                b.getTotalPrice(),
                b.getStatus(),
                b.getExpiresAt(),
                b.getConfirmedAt(),
                b.getCreatedAt());
    }
}
