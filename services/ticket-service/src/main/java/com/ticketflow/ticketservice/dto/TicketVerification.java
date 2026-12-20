package com.ticketflow.ticketservice.dto;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;

/** Status check for a control code: no personal data, no customer id (FR-011). */
public record TicketVerification(boolean valid, TicketStatus status, Long eventId,
                                 String eventTitle, String ticketCategory) {

    public static TicketVerification from(Ticket t) {
        return new TicketVerification(t.getStatus() == TicketStatus.ISSUED, t.getStatus(),
                t.getEventId(), t.getEventTitle(), t.getTicketCategory());
    }
}
