package com.ticketflow.ticketservice.events;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class BookingEventListener {

    private final BookingEventHandler handler;

    public BookingEventListener(BookingEventHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}")
    public void onBookingConfirmed(String message) {
        handler.handleBookingConfirmed(message);
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}")
    public void onBookingCancelled(String message) {
        handler.handleBookingCancelled(message);
    }
}
