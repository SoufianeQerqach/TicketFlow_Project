package com.ticketflow.paymentservice.dto;

import com.ticketflow.paymentservice.entities.PaymentAttempt;
import com.ticketflow.paymentservice.entities.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long bookingId,
        Long customerId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String provider,
        String externalReference,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentResponse from(PaymentAttempt p) {
        return new PaymentResponse(p.getId(), p.getBookingId(), p.getCustomerId(), p.getAmount(),
                p.getCurrency(), p.getStatus(), p.getProvider(), p.getExternalReference(),
                p.getFailureReason(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
