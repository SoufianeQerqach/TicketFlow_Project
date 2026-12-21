package com.ticketflow.ticketservice.dto;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;
import java.time.Instant;

public record TicketResponse(
        Long id,
        String code,
        Long bookingId,
        int sequenceNumber,
        Long customerId,
        Long eventId,
        String eventTitle,
        String ticketCategory,
        TicketStatus status,
        Instant issuedAt,
        Instant usedAt) {

    public static TicketResponse from(Ticket t) {
        return new TicketResponse(t.getId(), t.getCode(), t.getBookingId(), t.getSequenceNumber(),
                t.getCustomerId(), t.getEventId(), t.getEventTitle(), t.getTicketCategory(),
                t.getStatus(), t.getIssuedAt(), t.getUsedAt());
    }
}
