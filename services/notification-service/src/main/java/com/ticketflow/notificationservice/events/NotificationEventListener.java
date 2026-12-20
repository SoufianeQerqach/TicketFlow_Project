package com.ticketflow.notificationservice.events;

import com.ticketflow.notificationservice.service.NotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Kafka entry point: parses the envelope and delegates; everything else is in NotificationService. */
@Component
public class NotificationEventListener {

    private final NotificationService service;
    private final ObjectMapper objectMapper;

    public NotificationEventListener(NotificationService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = {
            "${ticketflow.kafka.topics.booking-created:ticketflow.booking.created}",
            "${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}",
            "${ticketflow.kafka.topics.booking-expired:ticketflow.booking.expired}",
            "${ticketflow.kafka.topics.payment-failed:ticketflow.payment.failed}",
            "${ticketflow.kafka.topics.ticket-issued:ticketflow.ticket.issued}"})
    public void onEvent(String message) {
        handle(message);
    }

    /** Parses one event and creates its notification (also called directly by tests). */
    public void handle(String json) {
        SourceEnvelope event = objectMapper.readValue(json, SourceEnvelope.class);
        if (event.eventId() == null || event.payload() == null || event.payload().customerId() == null) {
            throw new IllegalArgumentException("Malformed event: eventId and payload.customerId are required");
        }
        service.ingest(event);
    }
}
