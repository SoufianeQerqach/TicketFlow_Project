package com.ticketflow.paymentservice.outbox;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Records events in the outbox table (inside the caller's transaction) and relays them to Kafka.
 * An event is marked published only after the broker acknowledged it (at-least-once delivery;
 * consumers are idempotent).
 */
@Component
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);

    private final OutboxEventRepo repo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxService(OutboxEventRepo repo,
                         @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate,
                         ObjectMapper objectMapper, Clock clock) {
        this.repo = repo;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public OutboxEvent enqueue(String eventType, String topic, String aggregateId,
                               String correlationId, Object payload) {
        Instant now = Instant.now(clock);
        DomainEventEnvelope<Object> envelope =
                DomainEventEnvelope.of(eventType, aggregateId, correlationId, now, payload);
        try {
            return repo.save(new OutboxEvent(envelope.eventId(), eventType, topic, aggregateId,
                    envelope.correlationId(), objectMapper.writeValueAsString(envelope), now));
        } catch (JacksonException e) {
            throw new IllegalStateException("Cannot serialize " + eventType + " for " + aggregateId, e);
        }
    }

    @Scheduled(fixedDelayString = "${ticketflow.outbox.poll-delay-ms:5000}")
    @Transactional
    public void relayPending() {
        if (kafkaTemplate == null) {
            return;
        }
        List<OutboxEvent> pending = repo.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent outbox : pending) {
            try {
                kafkaTemplate.send(outbox.getTopic(), outbox.getAggregateId(), outbox.getPayload())
                        .get(5, TimeUnit.SECONDS);
                outbox.markPublished(Instant.now(clock));
                log.info("Published {} [eventId={}, topic={}]", outbox.getEventType(),
                        outbox.getEventId(), outbox.getTopic());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                log.warn("Kafka unavailable, outbox event {} stays pending: {}",
                        outbox.getEventId(), e.getMessage());
                return;
            }
        }
    }
}
