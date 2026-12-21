package com.ticketflow.notificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.notificationservice.channel.EmailChannel;
import com.ticketflow.notificationservice.clients.CustomerClient;
import com.ticketflow.notificationservice.clients.CustomerView;
import com.ticketflow.notificationservice.entities.NotificationRequest;
import com.ticketflow.notificationservice.events.NotificationEventListener;
import com.ticketflow.notificationservice.repos.NotificationRequestRepo;
import com.ticketflow.notificationservice.service.NotificationService;
import feign.FeignException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "ticketflow.notification.max-attempts=3"})
@AutoConfigureMockMvc
class NotificationFlowTest {

    private static final AtomicLong CUSTOMER_IDS = new AtomicLong(100);

    @Autowired NotificationEventListener listener;
    @Autowired NotificationService service;
    @Autowired NotificationRequestRepo repo;
    @Autowired MockMvc mockMvc;
    @MockitoBean CustomerClient customers;
    @MockitoBean EmailChannel channel;

    private static String event(String eventId, String type, long customerId) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":"1.0","correlationId":"corr-n",
                 "payload":{"bookingId":12,"customerId":%d,"eventTitle":"Jazz night","quantity":2,
                            "totalPrice":300.00,"amount":300.00,"ticketCount":2,"reason":"DECLINED"}}
                """.formatted(eventId, type, customerId);
    }

    private long customer(boolean emailEnabled) {
        long id = CUSTOMER_IDS.incrementAndGet();
        when(customers.get(id)).thenReturn(new CustomerView(id, "c" + id + "@example.com", emailEnabled, "ACTIVE"));
        return id;
    }

    private NotificationRequest request(String eventId) {
        return repo.findBySourceEventId(eventId).orElseThrow();
    }

    @Test
    void aConfirmedBookingIsNotifiedByEmail() {
        long customer = customer(true);
        String eventId = UUID.randomUUID().toString();

        listener.handle(event(eventId, "BookingConfirmed", customer));

        NotificationRequest n = request(eventId);
        assertThat(n.getStatus().name()).isEqualTo("SENT");
        assertThat(n.getRecipient()).isEqualTo("c" + customer + "@example.com");
        verify(channel).send(eq("c" + customer + "@example.com"), contains("confirmée"), anyString());
    }

    @Test
    void theSameEventIsNeverNotifiedTwice() {
        long customer = customer(true);
        String eventId = UUID.randomUUID().toString();

        listener.handle(event(eventId, "TicketIssued", customer));
        listener.handle(event(eventId, "TicketIssued", customer));

        verify(channel, times(1)).send(anyString(), anyString(), anyString());
        assertThat(repo.findAll().stream().filter(n -> eventId.equals(n.getSourceEventId()))).hasSize(1);
    }

    @Test
    void unsubscribedCustomersAreSkipped() {
        long customer = customer(false);
        String eventId = UUID.randomUUID().toString();

        listener.handle(event(eventId, "BookingCreated", customer));

        assertThat(request(eventId).getStatus().name()).isEqualTo("SKIPPED");
        verify(channel, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void unsupportedEventTypesAreIgnored() {
        long customer = customer(true);
        String eventId = UUID.randomUUID().toString();

        listener.handle(event(eventId, "SomethingElse", customer));

        assertThat(repo.existsBySourceEventId(eventId)).isFalse();
    }

    @Test
    void aChannelFailureKeepsTheNotificationForARetryThenSucceeds() {
        long customer = customer(true);
        String eventId = UUID.randomUUID().toString();
        doThrow(new IllegalStateException("smtp down")).when(channel).send(anyString(), anyString(), anyString());

        listener.handle(event(eventId, "PaymentFailed", customer)); // must not throw

        NotificationRequest n = request(eventId);
        assertThat(n.getStatus().name()).isEqualTo("PENDING");
        assertThat(n.getAttempts()).isEqualTo(1);
        assertThat(n.getLastError()).contains("smtp down");

        doNothing().when(channel).send(anyString(), anyString(), anyString());
        service.retryPending();

        n = request(eventId);
        assertThat(n.getStatus().name()).isEqualTo("SENT");
        assertThat(n.getAttempts()).isEqualTo(2);
    }

    @Test
    void retriesAreBoundedThenTheNotificationIsMarkedFailed() {
        long customer = customer(true);
        String eventId = UUID.randomUUID().toString();
        doThrow(new IllegalStateException("smtp down")).when(channel).send(anyString(), anyString(), anyString());

        listener.handle(event(eventId, "BookingExpired", customer)); // attempt 1
        service.retryPending();                                       // attempt 2
        service.retryPending();                                       // attempt 3 -> FAILED
        service.retryPending();                                       // nothing left to retry

        NotificationRequest n = request(eventId);
        assertThat(n.getStatus().name()).isEqualTo("FAILED");
        assertThat(n.getAttempts()).isEqualTo(3);
    }

    @Test
    void anUnavailableCustomerServiceDelaysTheNotificationWithoutLosingIt() {
        long customer = CUSTOMER_IDS.incrementAndGet();
        String eventId = UUID.randomUUID().toString();
        when(customers.get(customer)).thenThrow(new IllegalStateException("customer-service unavailable"));

        listener.handle(event(eventId, "BookingConfirmed", customer));
        assertThat(request(eventId).getStatus().name()).isEqualTo("PENDING");
        verify(channel, never()).send(anyString(), anyString(), anyString());

        org.mockito.Mockito.doReturn(new CustomerView(customer, "late@example.com", true, "ACTIVE"))
                .when(customers).get(customer);
        service.retryPending();

        assertThat(request(eventId).getStatus().name()).isEqualTo("SENT");
    }

    @Test
    void anUnknownCustomerIsSkipped() {
        long customer = CUSTOMER_IDS.incrementAndGet();
        String eventId = UUID.randomUUID().toString();
        FeignException notFound = mock(FeignException.class);
        when(notFound.status()).thenReturn(404);
        when(customers.get(customer)).thenThrow(notFound);

        listener.handle(event(eventId, "BookingConfirmed", customer));

        assertThat(request(eventId).getStatus().name()).isEqualTo("SKIPPED");
    }

    @Test
    void notificationsAreObservableAndPaginationIsBounded() throws Exception {
        long customer = customer(true);
        listener.handle(event(UUID.randomUUID().toString(), "BookingConfirmed", customer));

        mockMvc.perform(get("/api/v1/notifications").param("customerId", String.valueOf(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("SENT"));
        mockMvc.perform(get("/api/v1/notifications").param("size", "500")).andExpect(status().isBadRequest());
    }

    @Test
    void malformedEventsAreRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> listener.handle("{\"eventType\":\"BookingConfirmed\",\"payload\":{\"bookingId\":1}}"));
        verify(channel, never()).send(any(), any(), any());
    }
}
