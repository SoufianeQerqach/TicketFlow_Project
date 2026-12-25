package com.ticketflow.ticketservice.service;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.events.TicketIssuedPayload;
import com.ticketflow.ticketservice.exceptions.TicketNotFoundException;
import com.ticketflow.ticketservice.outbox.OutboxService;
import com.ticketflow.ticketservice.repos.TicketRepo;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TicketService {

    public static final int MAX_PAGE_SIZE = 50;

    private final TicketRepo tickets;
    private final OutboxService outbox;
    private final Clock clock;
    private final String issuedTopic;

    public TicketService(TicketRepo tickets, OutboxService outbox, Clock clock,
                         @Value("${ticketflow.kafka.topics.ticket-issued:ticketflow.ticket.issued}") String issuedTopic) {
        this.tickets = tickets;
        this.outbox = outbox;
        this.clock = clock;
        this.issuedTopic = issuedTopic;
    }

    /**
     * Issues one unique ticket per booked seat after BookingConfirmed (FR-011).
     * Idempotent: a booking that already has tickets is never issued twice.
     */
    public List<Ticket> issueForBooking(Long bookingId, Long customerId, Long eventId, String eventTitle,
                                        String ticketCategory, int quantity, String correlationId) {
        return issueForBooking(bookingId, customerId, null, eventId, eventTitle, ticketCategory, quantity, correlationId);
    }

    public List<Ticket> issueForBooking(Long bookingId, Long customerId, String customerSub, Long eventId,
                                        String eventTitle, String ticketCategory, int quantity, String correlationId) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        if (tickets.existsByBookingId(bookingId)) {
            return tickets.findByBookingId(bookingId);
        }
        Instant now = Instant.now(clock);
        String category = ticketCategory == null ? "STANDARD" : ticketCategory;
        String title = eventTitle == null ? "Event " + eventId : eventTitle;
        List<Ticket> issued = new ArrayList<>();
        for (int seq = 1; seq <= quantity; seq++) {
            Ticket ticket = new Ticket(bookingId, seq, customerId, eventId, title, category, now);
            ticket.assignCustomerSub(customerSub);
            issued.add(tickets.save(ticket));
        }
        outbox.enqueue("TicketIssued", issuedTopic, "booking-" + bookingId, correlationId,
                new TicketIssuedPayload(bookingId, customerId, eventId, title, category, quantity));
        return issued;
    }

    /** BookingCancelled: tickets that were not used become VOID. */
    public int voidForBooking(Long bookingId) {
        int voided = 0;
        for (Ticket ticket : tickets.findByBookingId(bookingId)) {
            if (ticket.voidTicket()) {
                voided++;
            }
        }
        return voided;
    }

    @Transactional(readOnly = true)
    public Ticket getByCode(String code) {
        return tickets.findByCode(code).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
    }

    /** Door control: a ticket can be used once. */
    public Ticket use(String code) {
        Ticket ticket = getByCode(code);
        ticket.use(Instant.now(clock));
        return ticket;
    }

    @Transactional(readOnly = true)
    public Ticket get(Long id) {
        return tickets.findById(id).orElseThrow(() -> new TicketNotFoundException("Ticket " + id + " not found"));
    }

    @Transactional(readOnly = true)
    public Page<Ticket> listForCustomerSub(String customerSub, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "issuedAt").and(Sort.by(Sort.Direction.ASC, "id")));
        return tickets.findByCustomerSub(customerSub, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Ticket> list(Long customerId, Long bookingId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "issuedAt").and(Sort.by(Sort.Direction.ASC, "id")));
        if (bookingId != null) {
            return tickets.findByBookingId(bookingId, pageable);
        }
        if (customerId != null) {
            return tickets.findByCustomerId(customerId, pageable);
        }
        return tickets.findAll(pageable);
    }
}
