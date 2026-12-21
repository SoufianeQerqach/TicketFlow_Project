package com.ticketflow.bookingservice.events;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    private final PaymentEventHandler handler;

    public PaymentEventListener(PaymentEventHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = "${ticketflow.kafka.topics.payment-succeeded:ticketflow.payment.succeeded}")
    public void onPaymentSucceeded(String message) {
        handler.handlePaymentSucceeded(message);
    }
}
