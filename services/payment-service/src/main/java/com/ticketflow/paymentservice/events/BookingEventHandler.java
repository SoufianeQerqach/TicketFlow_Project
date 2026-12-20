package com.ticketflow.paymentservice.events;

import com.ticketflow.paymentservice.entities.ProcessedEvent;
import com.ticketflow.paymentservice.repos.ProcessedEventRepo;
import com.ticketflow.paymentservice.service.PaymentService;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Idempotent processing of booking events: each eventId is handled at most once. */
@Service
public class BookingEventHandler {

    private static final Logger log = LoggerFactory.getLogger(BookingEventHandler.class);

    private final PaymentService payments;
    private final ProcessedEventRepo processed;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public BookingEventHandler(PaymentService payments, ProcessedEventRepo processed,
                               ObjectMapper objectMapper, Clock clock) {
        this.payments = payments;
        this.processed = processed;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public void handleBookingCreated(String json) {
        BookingEnvelope event = parse(json);
        if (!firstTime(event)) {
            return;
        }
        BookingEnvelope.Payload p = event.payload();
        payments.createForBooking(p.bookingId(), p.customerId(), p.totalPrice());
        log.info("Payment attempt prepared for booking {}", p.bookingId());
    }

    @Transactional
    public void handleBookingCancelled(String json) {
        BookingEnvelope event = parse(json);
        if (firstTime(event)) {
            payments.onBookingCancelled(event.payload().bookingId(), event.correlationId());
        }
    }

    @Transactional
    public void handleBookingExpired(String json) {
        BookingEnvelope event = parse(json);
        if (firstTime(event)) {
            payments.onBookingExpired(event.payload().bookingId());
        }
    }

    private BookingEnvelope parse(String json) {
        BookingEnvelope event = objectMapper.readValue(json, BookingEnvelope.class);
        if (event.eventId() == null || event.payload() == null || event.payload().bookingId() == null) {
            throw new IllegalArgumentException("Malformed booking event");
        }
        return event;
    }

    private boolean firstTime(BookingEnvelope event) {
        if (processed.existsById(event.eventId())) {
            log.debug("Event {} already processed, ignored", event.eventId());
            return false;
        }
        processed.save(new ProcessedEvent(event.eventId(), Instant.now(clock)));
        return true;
    }
}
