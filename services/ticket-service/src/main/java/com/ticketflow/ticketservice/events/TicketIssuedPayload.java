package com.ticketflow.ticketservice.events;

/** Payload of TicketIssued: ids and counts only, never the ticket codes (§7.3, §3.5). */
public record TicketIssuedPayload(
        Long bookingId,
        Long customerId,
        Long eventId,
        String eventTitle,
        String ticketCategory,
        int ticketCount) {
}
