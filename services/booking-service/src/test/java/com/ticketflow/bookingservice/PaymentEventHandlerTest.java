package com.ticketflow.bookingservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.entities.OutboxEvent;
import com.ticketflow.bookingservice.events.PaymentEventHandler;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.repos.OutboxEventRepo;
import com.ticketflow.bookingservice.service.BookingService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.booking.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"})
class PaymentEventHandlerTest {

    private static final AtomicLong EVENT_IDS = new AtomicLong(30000);

    @Autowired PaymentEventHandler handler;
    @Autowired BookingService bookings;
    @Autowired BookingRepo bookingRepo;
    @Autowired OutboxEventRepo outbox;
    @MockitoBean EventClient events;
    @MockitoBean org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder;

    private Booking pendingBooking() {
        Long eventId = EVENT_IDS.incrementAndGet();
        when(events.get(eventId)).thenReturn(new EventView(eventId, "Jazz night",
                Instant.now().plus(30, ChronoUnit.DAYS), new BigDecimal("150.00"), 10, "PUBLISHED"));
        return bookings.book(eventId, 42L, 1);
    }

    private static String paymentSucceeded(long bookingId) {
        return """
                {"eventId":"e-%d","eventType":"PaymentSucceeded","schemaVersion":"1.0","correlationId":"corr-pay",
                 "payload":{"paymentId":7,"bookingId":%d,"customerId":42,"amount":150.00,"currency":"MAD","status":"SUCCEEDED"}}
                """.formatted(bookingId, bookingId);
    }

    private List<String> eventTypes(Booking b) {
        return outbox.findAll().stream().filter(e -> ("booking-" + b.getId()).equals(e.getAggregateId()))
                .map(OutboxEvent::getEventType).toList();
    }

    @Test
    void paymentSucceededConfirmsTheBookingOnceEvenIfRedelivered() {
        Booking booking = pendingBooking();

        handler.handlePaymentSucceeded(paymentSucceeded(booking.getId()));
        handler.handlePaymentSucceeded(paymentSucceeded(booking.getId()));

        assertThat(bookingRepo.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
        assertThat(eventTypes(booking)).containsExactly("BookingCreated", "BookingConfirmed");
    }

    @Test
    void anUnconfirmableBookingIsLoggedNotRetriedForever() {
        Booking booking = pendingBooking();
        bookings.cancel(booking.getId());

        handler.handlePaymentSucceeded(paymentSucceeded(booking.getId())); // must not throw
        handler.handlePaymentSucceeded(paymentSucceeded(987654L));        // unknown booking, must not throw

        assertThat(bookingRepo.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CANCELLED);
    }
}
