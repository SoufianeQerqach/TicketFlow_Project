package com.ticketflow.notificationservice.dto;

import com.ticketflow.notificationservice.entities.NotificationRequest;
import com.ticketflow.notificationservice.entities.NotificationStatus;
import java.time.Instant;

public record NotificationResponse(
        Long id,
        String eventType,
        Long customerId,
        String channel,
        String subject,
        NotificationStatus status,
        int attempts,
        String lastError,
        Instant createdAt,
        Instant sentAt) {

    public static NotificationResponse from(NotificationRequest n) {
        return new NotificationResponse(n.getId(), n.getEventType(), n.getCustomerId(), n.getChannel(),
                n.getSubject(), n.getStatus(), n.getAttempts(), n.getLastError(), n.getCreatedAt(), n.getSentAt());
    }
}
