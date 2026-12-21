package com.ticketflow.eventservice.events;

import java.math.BigDecimal;
import java.time.Instant;

public record EventLifecyclePayload(
        Long eventId,
        String title,
        String venue,
        String category,
        Instant startsAt,
        BigDecimal price,
        int capacity,
        String status) {
}
