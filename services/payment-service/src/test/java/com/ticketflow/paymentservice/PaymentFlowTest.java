package com.ticketflow.paymentservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.paymentservice.events.BookingEventHandler;
import com.ticketflow.paymentservice.outbox.OutboxEvent;
import com.ticketflow.paymentservice.outbox.OutboxEventRepo;
import com.ticketflow.paymentservice.repos.PaymentAttemptRepo;
import java.util.List;
import java.util.UUID;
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

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
class PaymentFlowTest {

    private static final AtomicLong BOOKING_IDS = new AtomicLong(5000);

    @Autowired MockMvc mockMvc;
    @Autowired BookingEventHandler handler;
    @Autowired PaymentAttemptRepo payments;
    @Autowired OutboxEventRepo outbox;
    @MockitoBean JwtDecoder jwtDecoder;

    private static String bookingEvent(String eventId, String type, long bookingId) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":"1.0","occurredAt":"2030-01-01T10:00:00Z",
                 "aggregateId":"booking-%d","correlationId":"corr-1",
                 "payload":{"bookingId":%d,"eventId":9,"customerId":42,"quantity":2,"totalPrice":300.00,"status":"PENDING","timestamp":"2030-01-01T10:00:00Z"}}
                """.formatted(eventId, type, bookingId, bookingId);
    }

    /** Creates the pending payment through the BookingCreated event and returns its id. */
    private Long paymentFor(long bookingId) {
        handler.handleBookingCreated(bookingEvent(UUID.randomUUID().toString(), "BookingCreated", bookingId));
        return payments.findByBookingId(bookingId).orElseThrow().getId();
    }

    private List<String> eventTypes(Long paymentId) {
        return outbox.findAll().stream()
                .filter(e -> ("payment-" + paymentId).equals(e.getAggregateId()))
                .map(OutboxEvent::getEventType).toList();
    }

    private void simulate(Long id, String scenario, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/v1/payments/{id}/simulate", id)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenario\":\"" + scenario + "\"}"))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void bookingCreatedPreparesOnePendingPaymentEvenWhenDeliveredTwice() {
        long booking = BOOKING_IDS.incrementAndGet();
        String eventId = UUID.randomUUID().toString();

        handler.handleBookingCreated(bookingEvent(eventId, "BookingCreated", booking));
        handler.handleBookingCreated(bookingEvent(eventId, "BookingCreated", booking));          // same event
        handler.handleBookingCreated(bookingEvent(UUID.randomUUID().toString(), "BookingCreated", booking)); // other event, same booking

        assertThat(payments.findAll().stream().filter(p -> p.getBookingId() == booking)).hasSize(1);
        var attempt = payments.findByBookingId(booking).orElseThrow();
        assertThat(attempt.getAmount()).isEqualByComparingTo("300.00");
        assertThat(attempt.getStatus().name()).isEqualTo("PENDING");
    }

    @Test
    void successfulSimulationPublishesPaymentSucceededExactlyOnce() throws Exception {
        Long id = paymentFor(BOOKING_IDS.incrementAndGet());

        simulate(id, "SUCCESS", 200);
        simulate(id, "SUCCESS", 200); // idempotent replay

        mockMvc.perform(get("/api/v1/payments/{id}", id)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(eventTypes(id)).containsExactly("PaymentSucceeded");
    }

    @Test
    void aFailedPaymentCanBeRetriedSuccessfully() throws Exception {
        Long id = paymentFor(BOOKING_IDS.incrementAndGet());

        simulate(id, "FAILURE", 200);
        mockMvc.perform(get("/api/v1/payments/{id}", id)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("DECLINED_BY_SIMULATED_PROVIDER"));

        simulate(id, "SUCCESS", 200);
        assertThat(eventTypes(id)).containsExactly("PaymentFailed", "PaymentSucceeded");
    }

    @Test
    void cancelledPaymentCannotSucceedAfterwards() throws Exception {
        Long id = paymentFor(BOOKING_IDS.incrementAndGet());

        simulate(id, "CANCEL", 200);
        simulate(id, "SUCCESS", 409);

        assertThat(eventTypes(id)).containsExactly("PaymentFailed");
    }

    @Test
    void cancellingAPaidBookingRefundsThePaymentOnce() {
        long booking = BOOKING_IDS.incrementAndGet();
        Long id = paymentFor(booking);
        mockSucceeded(id);

        String cancelEvent = UUID.randomUUID().toString();
        handler.handleBookingCancelled(bookingEvent(cancelEvent, "BookingCancelled", booking));
        handler.handleBookingCancelled(bookingEvent(cancelEvent, "BookingCancelled", booking));

        assertThat(payments.findById(id).orElseThrow().getStatus().name()).isEqualTo("REFUNDED");
        assertThat(eventTypes(id)).containsExactly("PaymentSucceeded", "PaymentRefunded");
    }

    @Test
    void expiredBookingCancelsTheUnpaidPaymentWithoutPaymentFailedEvent() {
        long booking = BOOKING_IDS.incrementAndGet();
        Long id = paymentFor(booking);

        handler.handleBookingExpired(bookingEvent(UUID.randomUUID().toString(), "BookingExpired", booking));

        assertThat(payments.findById(id).orElseThrow().getStatus().name()).isEqualTo("CANCELLED");
        assertThat(eventTypes(id)).isEmpty();
    }

    @Test
    void unknownPaymentIs404AndInvalidScenarioIs400() throws Exception {
        mockMvc.perform(get("/api/v1/payments/{id}", 987654)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isNotFound());
        Long id = paymentFor(BOOKING_IDS.incrementAndGet());
        simulate(id, "NOPE", 400);
        mockMvc.perform(get("/api/v1/payments").param("size", "500")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/payments")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCanFetchPaymentByBookingId() throws Exception {
        long bookingId = BOOKING_IDS.incrementAndGet();
        Long paymentId = paymentFor(bookingId);

        mockMvc.perform(get("/api/v1/payments/booking/{bookingId}", bookingId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId))
                .andExpect(jsonPath("$.bookingId").value(bookingId))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    private void mockSucceeded(Long id) {
        try {
            simulate(id, "SUCCESS", 200);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
