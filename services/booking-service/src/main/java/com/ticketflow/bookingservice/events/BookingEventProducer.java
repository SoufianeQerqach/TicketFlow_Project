package com.ticketflow.bookingservice.events;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.OutboxEvent;
import com.ticketflow.bookingservice.repos.OutboxEventRepo;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Records normalized domain events in the local outbox table inside the business transaction
 * and relays them asynchronously to Kafka (§7.3: BookingCreated, BookingConfirmed, BookingExpired, BookingCancelled).
 */
@Component
public class BookingEventProducer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventProducer.class);

    private final OutboxEventRepo outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String createdTopic;
    private final String confirmedTopic;
    private final String expiredTopic;
    private final String cancelledTopic;

    public BookingEventProducer(
            OutboxEventRepo outboxRepo,
            @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${ticketflow.kafka.topics.booking-created:ticketflow.booking.created}") String createdTopic,
            @Value("${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}") String confirmedTopic,
            @Value("${ticketflow.kafka.topics.booking-expired:ticketflow.booking.expired}") String expiredTopic,
            @Value("${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}") String cancelledTopic) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.createdTopic = createdTopic;
        this.confirmedTopic = confirmedTopic;
        this.expiredTopic = expiredTopic;
        this.cancelledTopic = cancelledTopic;
    }

    public OutboxEvent recordBookingCreated(Booking booking, String correlationId) {
        return enqueue("BookingCreated", createdTopic, booking, correlationId);
    }

    public OutboxEvent recordBookingConfirmed(Booking booking, String correlationId) {
        return enqueue("BookingConfirmed", confirmedTopic, booking, correlationId);
    }

    public OutboxEvent recordBookingExpired(Booking booking, String correlationId) {
        return enqueue("BookingExpired", expiredTopic, booking, correlationId);
    }

    public OutboxEvent recordBookingCancelled(Booking booking, String correlationId) {
        return enqueue("BookingCancelled", cancelledTopic, booking, correlationId);
    }

    private OutboxEvent enqueue(String eventType, String topic, Booking booking, String correlationId) {
        Instant now = Instant.now(clock);
        String aggregateId = "booking-" + booking.getId();
        BookingEvent payload = new BookingEvent(
                booking.getId(),
                booking.getEventId(),
                booking.getEventTitle(),
                booking.getCustomerId(),
                booking.getCustomerSub(),
                booking.getTicketCategory(),
                booking.getQuantity(),
                booking.getTotalPrice(),
                booking.getStatus().name(),
                booking.getExpiresAt(),
                now);
        DomainEventEnvelope<BookingEvent> envelope =
                DomainEventEnvelope.of(eventType, aggregateId, correlationId, now, payload);
        try {
            String json = objectMapper.writeValueAsString(envelope);
            return outboxRepo.save(new OutboxEvent(
                    envelope.eventId(),
                    envelope.eventType(),
                    topic,
                    envelope.aggregateId(),
                    envelope.correlationId(),
                    json,
                    now));
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize " + eventType + " for booking " + booking.getId(), e);
        }
    }

    @Scheduled(fixedDelayString = "${ticketflow.outbox.poll-delay-ms:5000}")
    @Transactional
    public void relayPendingOutboxEvents() {
        if (kafkaTemplate == null) {
            return;
        }
        List<OutboxEvent> pending = outboxRepo.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent outbox : pending) {
            try {
                // Mark as published only once the broker acknowledged the record
                kafkaTemplate.send(outbox.getTopic(), outbox.getAggregateId(), outbox.getPayload())
                        .get(5, java.util.concurrent.TimeUnit.SECONDS);
                outbox.markPublished(Instant.now(clock));
                log.info("Published {} [eventId={}, topic={}]",
                        outbox.getEventType(), outbox.getEventId(), outbox.getTopic());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException
                     | RuntimeException ex) {
                log.warn("Kafka unavailable, outbox event {} stays pending: {}",
                        outbox.getEventId(), ex.getMessage());
                break;
            }
        }
    }
}
