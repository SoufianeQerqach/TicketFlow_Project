package com.ticketflow.ticketservice.events;

import com.ticketflow.ticketservice.entities.ProcessedEvent;
import com.ticketflow.ticketservice.repos.ProcessedEventRepo;
import com.ticketflow.ticketservice.service.TicketService;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Idempotent consumer of booking events (each eventId handled at most once). */
@Service
public class BookingEventHandler {

    private static final Logger log = LoggerFactory.getLogger(BookingEventHandler.class);

    private final TicketService tickets;
    private final ProcessedEventRepo processed;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public BookingEventHandler(TicketService tickets, ProcessedEventRepo processed,
                               ObjectMapper objectMapper, Clock clock) {
        this.tickets = tickets;
        this.processed = processed;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public void handleBookingConfirmed(String json) {
        BookingEnvelope event = parse(json);
        if (!firstTime(event)) {
            return;
        }
        BookingEnvelope.Payload p = event.payload();
        tickets.issueForBooking(p.bookingId(), p.customerId(), p.customerSub(), p.eventId(), p.eventTitle(),
                p.ticketCategory(), p.quantity(), event.correlationId());
        log.info("Tickets issued for booking {}", p.bookingId());
    }

    @Transactional
    public void handleBookingCancelled(String json) {
        BookingEnvelope event = parse(json);
        if (firstTime(event)) {
            int voided = tickets.voidForBooking(event.payload().bookingId());
            log.info("{} ticket(s) voided for booking {}", voided, event.payload().bookingId());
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
            return false;
        }
        processed.save(new ProcessedEvent(event.eventId(), Instant.now(clock)));
        return true;
    }
}
