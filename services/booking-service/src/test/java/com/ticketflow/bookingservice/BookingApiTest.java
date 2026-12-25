package com.ticketflow.bookingservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.OutboxEvent;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.repos.OutboxEventRepo;
import com.ticketflow.bookingservice.service.BookingService;
import feign.FeignException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.booking.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
class BookingApiTest {

    private static final AtomicLong EVENT_IDS = new AtomicLong(1000);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    BookingService bookingService;

    @Autowired
    BookingRepo bookingRepo;

    @Autowired
    OutboxEventRepo outboxRepo;

    @MockitoBean
    EventClient events;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static RequestPostProcessor clientJwt(String sub) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject(sub));
    }

    private static RequestPostProcessor adminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-1"));
    }

    private Long eventWith(int capacity, String price, String status, Instant startsAt) {
        Long id = EVENT_IDS.incrementAndGet();
        when(events.get(id)).thenReturn(new EventView(id, "Jazz night", startsAt, new BigDecimal(price), capacity, status));
        return id;
    }

    private Long publishedEvent(int capacity) {
        return eventWith(capacity, "150.00", "PUBLISHED", Instant.now().plus(30, ChronoUnit.DAYS));
    }

    private static FeignException feignError(int status) {
        FeignException e = mock(FeignException.class);
        when(e.status()).thenReturn(status);
        return e;
    }

    private static String body(Long eventId, long customerId, int quantity) {
        return "{\"eventId\":" + eventId + ",\"customerId\":" + customerId + ",\"quantity\":" + quantity + "}";
    }

    private int book(Long eventId, long customerId, int quantity) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-" + customerId))
                        .contentType(MediaType.APPLICATION_JSON).content(body(eventId, customerId, quantity)))
                .andReturn().getResponse().getStatus();
    }

    private Integer bookedId(Long eventId, long customerId, int quantity) throws Exception {
        String json = mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-" + customerId))
                        .contentType(MediaType.APPLICATION_JSON).content(body(eventId, customerId, quantity)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    @Test
    void booksSeatsSnapshotsPriceAndEmitsBookingCreatedNotConfirmed() throws Exception {
        Long event = publishedEvent(10);

        String json = mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .header("X-Correlation-Id", "corr-test-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(event, 42, 2)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.customerId").value(42))
                .andExpect(jsonPath("$.ticketCategory").value("STANDARD"))
                .andExpect(jsonPath("$.eventTitle").value("Jazz night"))
                .andExpect(jsonPath("$.unitPrice").value(150.0))
                .andExpect(jsonPath("$.totalPrice").value(300.0))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        Integer bookingId = JsonPath.read(json, "$.id");
        String aggregateId = "booking-" + bookingId;

        List<OutboxEvent> recorded = outboxRepo.findAll().stream()
                .filter(e -> aggregateId.equals(e.getAggregateId()))
                .toList();
        assertThat(recorded).hasSize(1);
        assertThat(recorded.getFirst().getEventType()).isEqualTo("BookingCreated");
        assertThat(recorded.getFirst().getCorrelationId()).isEqualTo("corr-test-123");
        assertThat(recorded.getFirst().getPayload()).contains("\"schemaVersion\":\"1.0\"");

        // CLIENT cannot manually confirm a booking (ADMIN only)
        mockMvc.perform(post("/api/v1/bookings/{id}/confirm", bookingId).with(clientJwt("sub-42")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/bookings/{id}/confirm", bookingId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mockMvc.perform(post("/api/v1/bookings/{id}/confirm", bookingId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        List<String> eventTypes = outboxRepo.findAll().stream()
                .filter(e -> aggregateId.equals(e.getAggregateId()))
                .map(OutboxEvent::getEventType)
                .toList();
        assertThat(eventTypes).containsExactly("BookingCreated", "BookingConfirmed");
    }

    @Test
    void idempotencyKeyPreventsDoubleReservationAndRejectsMismatchedParameters() throws Exception {
        Long event = publishedEvent(2);
        String key = "idem-" + UUID.randomUUID();

        String first = mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(event, 42, 2)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer firstId = JsonPath.read(first, "$.id");

        mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(event, 42, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(firstId));

        mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(event, 42, 1)))
                .andExpect(status().isConflict());
    }

    @Test
    void overduePendingBookingExpiresAndRestoresSeatInventory() throws Exception {
        Long event = publishedEvent(2);

        Integer bookingId = bookedId(event, 42, 2);
        assertThat(book(event, 99, 1)).isEqualTo(409);

        Booking saved = bookingRepo.findById(bookingId.longValue()).orElseThrow();
        org.springframework.test.util.ReflectionTestUtils.setField(
                saved, "expiresAt", Instant.now().minus(1, ChronoUnit.MINUTES));
        bookingRepo.save(saved);

        int expired = bookingService.expireOverdueBookings();
        assertThat(expired).isGreaterThanOrEqualTo(1);

        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).with(clientJwt("sub-42")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"));

        assertThat(book(event, 99, 2)).isEqualTo(201);
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        Long event = publishedEvent(10);

        assertThat(book(event, 42, 0)).isEqualTo(400);
        assertThat(book(event, 42, 11)).isEqualTo(400);
        assertThat(book(event, 0, 1)).isEqualTo(400);
        mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":42,\"quantity\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/bookings").with(clientJwt("sub-42"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"eventId\":" + event + ",\"quantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void answers404WhenTheEventDoesNotExist() throws Exception {
        FeignException notFound = feignError(404);
        when(events.get(anyLong())).thenThrow(notFound);

        assertThat(book(987654L, 42, 1)).isEqualTo(404);
    }

    @Test
    void refusesAnEventThatIsNotOpenOrAlreadyStarted() throws Exception {
        Long closed = eventWith(10, "10.00", "CLOSED", Instant.now().plus(5, ChronoUnit.DAYS));
        Long draft = eventWith(10, "10.00", "DRAFT", Instant.now().plus(5, ChronoUnit.DAYS));
        Long past = eventWith(10, "10.00", "PUBLISHED", Instant.now().minus(1, ChronoUnit.HOURS));

        assertThat(book(closed, 42, 1)).isEqualTo(409);
        assertThat(book(draft, 42, 1)).isEqualTo(409);
        assertThat(book(past, 42, 1)).isEqualTo(409);
    }

    @Test
    void answers503WhenEventServiceIsDown() throws Exception {
        Long unreachable = publishedEvent(10);
        FeignException noConnection = feignError(-1);
        when(events.get(unreachable)).thenThrow(noConnection);
        Long failing = publishedEvent(10);
        FeignException serverError = feignError(500);
        when(events.get(failing)).thenThrow(serverError);

        assertThat(book(unreachable, 42, 1)).isEqualTo(503);
        assertThat(book(failing, 42, 1)).isEqualTo(503);
    }

    @Test
    void neverSellsMoreSeatsThanTheCapacity() throws Exception {
        Long event = publishedEvent(3);

        assertThat(book(event, 42, 2)).isEqualTo(201);
        assertThat(book(event, 42, 2)).isEqualTo(409);
        assertThat(book(event, 42, 1)).isEqualTo(201);
        assertThat(book(event, 42, 1)).isEqualTo(409);
    }

    @Test
    void cancellingGivesTheSeatsBack() throws Exception {
        Long event = publishedEvent(2);
        Integer id = bookedId(event, 42, 2);
        assertThat(book(event, 42, 1)).isEqualTo(409);

        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", id).with(clientJwt("sub-42")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(book(event, 42, 2)).isEqualTo(201);
        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", id).with(clientJwt("sub-42")))
                .andExpect(status().isConflict());
        assertThat(book(event, 42, 1)).isEqualTo(409);
    }

    @Test
    void concurrentBookingsOfTheLastSeatsCannotOversell() throws Exception {
        int capacity = 3;
        int attempts = 8;
        int rounds = 40;

        for (int round = 0; round < rounds; round++) {
            Long event = publishedEvent(capacity);

            ExecutorService pool = Executors.newFixedThreadPool(attempts);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                long customer = 100 + i;
                Callable<Integer> attempt = () -> {
                    start.await();
                    return book(event, customer, 1);
                };
                results.add(pool.submit(attempt));
            }
            start.countDown();

            int created = 0;
            for (Future<Integer> result : results) {
                int code = result.get();
                assertThat(code).isIn(201, 409);
                if (code == 201) {
                    created++;
                }
            }
            pool.shutdown();
            assertThat(created).as("seats sold in round %d", round).isEqualTo(capacity);
        }
    }

    @Test
    void readsABookingAndAnUnknownOneIs404() throws Exception {
        Long event = publishedEvent(10);
        Integer id = bookedId(event, 42, 1);

        mockMvc.perform(get("/api/v1/bookings/{id}", id).with(clientJwt("sub-42")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(event));
        mockMvc.perform(get("/api/v1/bookings/{id}", 987654).with(clientJwt("sub-42")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", 987654).with(clientJwt("sub-42")))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsPaginatedBookingsAndEnforcesJwtSubjectOnMeEndpoint() throws Exception {
        Long event = publishedEvent(10);
        long customer = 7000 + EVENT_IDS.incrementAndGet();
        bookedId(event, customer, 1);
        bookedId(event, customer, 2);
        bookedId(event, customer + 1, 1);

        // CLIENT cannot list all bookings (ADMIN only)
        mockMvc.perform(get("/api/v1/bookings").with(clientJwt("sub-" + customer)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/bookings").with(adminJwt()).param("customerId", String.valueOf(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2));

        // Anonymous rejected on /api/v1/me/bookings
        mockMvc.perform(get("/api/v1/me/bookings").param("customerId", String.valueOf(customer)))
                .andExpect(status().isUnauthorized());

        // /api/v1/me/bookings isolates strictly to the verified JWT subject
        mockMvc.perform(get("/api/v1/me/bookings").with(clientJwt("sub-" + customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }
}
