package com.ticketflow.eventservice.dto;

import com.ticketflow.eventservice.entities.TicketTier;
import java.math.BigDecimal;

public record TicketTierResponse(
        Long id,
        Long eventId,
        String name,
        BigDecimal price,
        int capacity
) {
    public static TicketTierResponse from(TicketTier tier) {
        return new TicketTierResponse(
                tier.getId(),
                tier.getEventId(),
                tier.getName(),
                tier.getPrice(),
                tier.getCapacity());
    }
}
