package com.ticketflow.paymentservice.outbox;

import java.time.Instant;
import java.util.UUID;

/** Normalized Kafka domain event envelope (§7.3). */
public record DomainEventEnvelope<T>(
        String eventId,
        String eventType,
        String schemaVersion,
        Instant occurredAt,
        String aggregateId,
        String correlationId,
        T payload) {

    public static <T> DomainEventEnvelope<T> of(String eventType, String aggregateId,
                                                String correlationId, Instant occurredAt, T payload) {
        return new DomainEventEnvelope<>(
                UUID.randomUUID().toString(),
                eventType,
                "1.0",
                occurredAt,
                aggregateId,
                (correlationId == null || correlationId.isBlank()) ? UUID.randomUUID().toString() : correlationId,
                payload);
    }
}
