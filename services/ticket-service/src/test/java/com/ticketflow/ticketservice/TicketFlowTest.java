package com.ticketflow.ticketservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.events.BookingEventHandler;
import com.ticketflow.ticketservice.outbox.OutboxEvent;
import com.ticketflow.ticketservice.outbox.OutboxEventRepo;
import com.ticketflow.ticketservice.repos.TicketRepo;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
class TicketFlowTest {

    private static final AtomicLong BOOKING_IDS = new AtomicLong(8000);

    @Autowired MockMvc mockMvc;
    @Autowired BookingEventHandler handler;
    @Autowired TicketRepo tickets;
    @Autowired OutboxEventRepo outbox;
    @MockitoBean JwtDecoder jwtDecoder;

    private static RequestPostProcessor clientJwt(String sub) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject(sub));
    }

    private static RequestPostProcessor organizerJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"))
                .jwt(j -> j.subject("org-1"));
    }

    private static RequestPostProcessor adminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-1"));
    }

    private static String bookingEvent(String eventId, String type, long bookingId, long customerId, int quantity) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":"1.0","occurredAt":"2030-01-01T10:00:00Z",
                 "aggregateId":"booking-%d","correlationId":"corr-t",
                 "payload":{"bookingId":%d,"eventId":9,"eventTitle":"Jazz night","customerId":%d,
                            "customerSub":"sub-%d","ticketCategory":"VIP","quantity":%d,"totalPrice":300.00,"status":"CONFIRMED"}}
                """.formatted(eventId, type, bookingId, bookingId, customerId, customerId, quantity);
    }

    private List<Ticket> issue(long booking, long customer, int quantity) {
        handler.handleBookingConfirmed(bookingEvent(UUID.randomUUID().toString(), "BookingConfirmed", booking, customer, quantity));
        return tickets.findByBookingId(booking);
    }

    @Test
    void bookingConfirmedIssuesOneUniqueTicketPerSeatAndPublishesTicketIssuedOnce() {
        long booking = BOOKING_IDS.incrementAndGet();
        String eventId = UUID.randomUUID().toString();

        handler.handleBookingConfirmed(bookingEvent(eventId, "BookingConfirmed", booking, 42, 3));
        handler.handleBookingConfirmed(bookingEvent(eventId, "BookingConfirmed", booking, 42, 3));
        handler.handleBookingConfirmed(bookingEvent(UUID.randomUUID().toString(), "BookingConfirmed", booking, 42, 3));

        List<Ticket> issued = tickets.findByBookingId(booking);
        assertThat(issued).hasSize(3);
        assertThat(issued.stream().map(Ticket::getCode).distinct()).hasSize(3);
        assertThat(issued).allSatisfy(t -> {
            assertThat(t.getCode()).hasSize(24).matches("[A-Za-z0-9_-]+");
            assertThat(t.getTicketCategory()).isEqualTo("VIP");
        });
        long events = outbox.findAll().stream()
                .filter(e -> ("booking-" + booking).equals(e.getAggregateId()) && "TicketIssued".equals(e.getEventType()))
                .count();
        assertThat(events).isEqualTo(1);
    }

    @Test
    void ticketIssuedEventAndVerificationExposeNoPersonalDataNorTicketCodes() throws Exception {
        long booking = BOOKING_IDS.incrementAndGet();
        Ticket ticket = issue(booking, 4242, 1).getFirst();

        OutboxEvent published = outbox.findAll().stream()
                .filter(e -> ("booking-" + booking).equals(e.getAggregateId())).findFirst().orElseThrow();
        assertThat(published.getPayload()).doesNotContain(ticket.getCode());

        // Public verification endpoint (no token needed)
        mockMvc.perform(get("/api/v1/tickets/verify/{code}", ticket.getCode()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.customerId").doesNotExist());
        mockMvc.perform(get("/api/v1/tickets/verify/{code}", "does-not-exist"))
                .andExpect(status().isNotFound());
    }

    @Test
    void aTicketCanBeUsedOnlyOnceByOrganizerOrAdmin() throws Exception {
        Ticket ticket = issue(BOOKING_IDS.incrementAndGet(), 42, 1).getFirst();

        // CLIENT cannot mark a ticket as used
        mockMvc.perform(post("/api/v1/tickets/verify/{code}/use", ticket.getCode()).with(clientJwt("sub-42")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/tickets/verify/{code}/use", ticket.getCode()).with(organizerJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("USED"))
                .andExpect(jsonPath("$.valid").value(false));
        mockMvc.perform(post("/api/v1/tickets/verify/{code}/use", ticket.getCode()).with(organizerJwt()))
                .andExpect(status().isConflict());
    }

    @Test
    void cancellingTheBookingVoidsUnusedTicketsOnly() {
        long booking = BOOKING_IDS.incrementAndGet();
        List<Ticket> issued = issue(booking, 42, 2);
        issued.getFirst().use(java.time.Instant.now());
        tickets.save(issued.getFirst());

        handler.handleBookingCancelled(bookingEvent(UUID.randomUUID().toString(), "BookingCancelled", booking, 42, 2));

        List<String> statuses = tickets.findByBookingId(booking).stream()
                .map(t -> t.getStatus().name()).sorted().toList();
        assertThat(statuses).containsExactly("USED", "VOID");
    }

    @Test
    void myTicketsRequireJwtAndAreIsolatedPerSubject() throws Exception {
        long customer = 90000 + BOOKING_IDS.incrementAndGet();
        issue(BOOKING_IDS.incrementAndGet(), customer, 2);
        issue(BOOKING_IDS.incrementAndGet(), customer + 1, 1);

        mockMvc.perform(get("/api/v1/me/tickets").param("customerId", String.valueOf(customer)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/tickets").with(clientJwt("sub-" + customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/tickets").with(clientJwt("sub-" + customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets").with(adminJwt()).param("size", "500"))
                .andExpect(status().isBadRequest());
    }
}
