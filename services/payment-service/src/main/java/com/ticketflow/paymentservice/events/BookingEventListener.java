package com.ticketflow.paymentservice.events;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class BookingEventListener {

    private final BookingEventHandler handler;

    public BookingEventListener(BookingEventHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.booking-created:ticketflow.booking.created}")
    public void onBookingCreated(String message) {
        handler.handleBookingCreated(message);
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}")
    public void onBookingCancelled(String message) {
        handler.handleBookingCancelled(message);
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.booking-expired:ticketflow.booking.expired}")
    public void onBookingExpired(String message) {
        handler.handleBookingExpired(message);
    }
}
