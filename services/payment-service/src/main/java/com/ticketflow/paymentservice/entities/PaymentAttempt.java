package com.ticketflow.paymentservice.entities;

import com.ticketflow.paymentservice.exceptions.PaymentRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One payment attempt for a booking. Transitions (FR-009, FR-012):
 * PENDING|FAILED -> SUCCEEDED, PENDING -> FAILED, PENDING|FAILED -> CANCELLED, SUCCEEDED -> REFUNDED.
 * Every transition method returns true only when the state really changed, so that callers
 * publish a domain event exactly once (idempotence).
 */
@Entity
@Table(name = "payment_attempts")
public class PaymentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private Long bookingId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "external_reference", nullable = false, unique = true, length = 64)
    private String externalReference;

    @Column(name = "failure_reason", length = 200)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentAttempt() {
    }

    public PaymentAttempt(Long bookingId, Long customerId, BigDecimal amount, String currency,
                          String provider, Instant now) {
        this.bookingId = bookingId;
        this.customerId = customerId;
        this.amount = amount;
        this.currency = currency;
        this.provider = provider;
        this.externalReference = UUID.randomUUID().toString();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean markSucceeded(Instant now) {
        if (status == PaymentStatus.SUCCEEDED) {
            return false;
        }
        if (status != PaymentStatus.PENDING && status != PaymentStatus.FAILED) {
            throw new PaymentRuleException("Cannot succeed a payment in status " + status);
        }
        change(PaymentStatus.SUCCEEDED, null, now);
        return true;
    }

    public boolean markFailed(String reason, Instant now) {
        if (status == PaymentStatus.FAILED) {
            return false;
        }
        if (status != PaymentStatus.PENDING) {
            throw new PaymentRuleException("Cannot fail a payment in status " + status);
        }
        change(PaymentStatus.FAILED, reason, now);
        return true;
    }

    public boolean markCancelled(String reason, Instant now) {
        if (status == PaymentStatus.CANCELLED) {
            return false;
        }
        if (status != PaymentStatus.PENDING && status != PaymentStatus.FAILED) {
            throw new PaymentRuleException("Cannot cancel a payment in status " + status);
        }
        change(PaymentStatus.CANCELLED, reason, now);
        return true;
    }

    public boolean markRefunded(Instant now) {
        if (status == PaymentStatus.REFUNDED) {
            return false;
        }
        if (status != PaymentStatus.SUCCEEDED) {
            throw new PaymentRuleException("Only a SUCCEEDED payment can be refunded, but it is " + status);
        }
        change(PaymentStatus.REFUNDED, null, now);
        return true;
    }

    private void change(PaymentStatus newStatus, String reason, Instant now) {
        this.status = newStatus;
        this.failureReason = reason;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public Long getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public String getProvider() { return provider; }
    public String getExternalReference() { return externalReference; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
