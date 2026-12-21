package com.ticketflow.bookingservice.events;

import com.ticketflow.bookingservice.exceptions.BookingRuleException;
import com.ticketflow.bookingservice.exceptions.ResourceNotFoundException;
import com.ticketflow.bookingservice.service.BookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * A booking is confirmed only after an admissible payment state (FR-010, §3.4).
 * BookingService.confirm is idempotent, so a redelivered PaymentSucceeded is harmless.
 */
@Service
public class PaymentEventHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventHandler.class);

    private final BookingService bookings;
    private final ObjectMapper objectMapper;

    public PaymentEventHandler(BookingService bookings, ObjectMapper objectMapper) {
        this.bookings = bookings;
        this.objectMapper = objectMapper;
    }

    public void handlePaymentSucceeded(String json) {
        PaymentEnvelope event = objectMapper.readValue(json, PaymentEnvelope.class);
        if (event.payload() == null || event.payload().bookingId() == null) {
            throw new IllegalArgumentException("Malformed payment event");
        }
        Long bookingId = event.payload().bookingId();
        try {
            bookings.confirm(bookingId, event.correlationId());
        } catch (ResourceNotFoundException | BookingRuleException e) {
            // Unknown, expired or cancelled booking: retrying would never help. A paid-but-unconfirmable
            // booking must be reconciled (refund), which is a later step.
            log.warn("Payment succeeded for booking {} but it cannot be confirmed: {}", bookingId, e.getMessage());
        }
    }
}
