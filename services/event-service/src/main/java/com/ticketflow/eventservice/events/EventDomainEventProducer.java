package com.ticketflow.eventservice.events;

import com.ticketflow.eventservice.entities.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class EventDomainEventProducer {

    private static final Logger log = LoggerFactory.getLogger(EventDomainEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String publishedTopic;
    private final String closedTopic;

    public EventDomainEventProducer(
            @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${ticketflow.kafka.topics.event-published:ticketflow.event.published}") String publishedTopic,
            @Value("${ticketflow.kafka.topics.event-closed:ticketflow.event.closed}") String closedTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.publishedTopic = publishedTopic;
        this.closedTopic = closedTopic;
    }

    public void sendEventPublished(Event event, String correlationId) {
        publish(publishedTopic, "EventPublished", event, correlationId);
    }

    public void sendEventClosed(Event event, String correlationId) {
        publish(closedTopic, "EventClosed", event, correlationId);
    }

    private void publish(String topic, String eventType, Event event, String correlationId) {
        String aggregateId = "event-" + event.getId();
        EventLifecyclePayload payload = new EventLifecyclePayload(
                event.getId(),
                event.getTitle(),
                event.getVenue(),
                event.getCategory(),
                event.getStartsAt(),
                event.getPrice(),
                event.getCapacity(),
                event.getStatus().name());
        DomainEventEnvelope<EventLifecyclePayload> envelope =
                DomainEventEnvelope.of(eventType, aggregateId, correlationId, payload);

        if (kafkaTemplate == null) {
            log.debug("KafkaTemplate unavailable, skipped publishing {} for {}", eventType, aggregateId);
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(envelope);
            kafkaTemplate.send(topic, aggregateId, json)
                    .whenComplete((res, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} for {}", eventType, aggregateId, ex);
                        } else {
                            log.info("Published {} [eventId={}, topic={}, key={}]",
                                    eventType, envelope.eventId(), topic, aggregateId);
                        }
                    });
        } catch (JacksonException e) {
            log.error("Failed to serialize {} for {}", eventType, aggregateId, e);
        } catch (RuntimeException e) {
            log.warn("Kafka unavailable while publishing {} for {}: {}", eventType, aggregateId, e.getMessage());
        }
    }
}
