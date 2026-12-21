package com.ticketflow.eventservice.dto;

import com.ticketflow.eventservice.entities.Event;
import com.ticketflow.eventservice.entities.EventStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record EventResponse(
        Long id,
        String title,
        String summary,
        String description,
        String category,
        String venue,
        String organizerName,
        Instant startsAt,
        BigDecimal price,
        int capacity,
        EventStatus status,
        Instant createdAt) {

    public static EventResponse from(Event e) {
        return new EventResponse(
                e.getId(),
                e.getTitle(),
                e.getSummary(),
                e.getDescription(),
                e.getCategory(),
                e.getVenue(),
                e.getOrganizerName(),
                e.getStartsAt(),
                e.getPrice(),
                e.getCapacity(),
                e.getStatus(),
                e.getCreatedAt());
    }
}
