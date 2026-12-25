package com.ticketflow.bookingservice.entities;

import com.ticketflow.bookingservice.exceptions.BookingRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "bookings")
public class Booking {

    public static final String DEFAULT_TICKET_CATEGORY = "STANDARD";
    public static final Duration DEFAULT_HOLD_DURATION = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    /** Snapshot when booking: title and unit price must not change if the event changes later. */
    @Column(name = "event_title", nullable = false, length = 150)
    private String eventTitle;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "customer_sub", length = 100)
    private String customerSub;

    @Column(name = "ticket_category", nullable = false, length = 80)
    private String ticketCategory = DEFAULT_TICKET_CATEGORY;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "total_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(name = "idempotency_key", unique = true, length = 120)
    private String idempotencyKey;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Booking() { // required by JPA
    }

    public Booking(Long eventId, String eventTitle, Long customerId, int quantity,
                   BigDecimal unitPrice, Instant createdAt) {
        this(eventId, eventTitle, customerId, DEFAULT_TICKET_CATEGORY, quantity,
                unitPrice, null, createdAt.plus(DEFAULT_HOLD_DURATION), createdAt);
    }

    public Booking(Long eventId, String eventTitle, Long customerId, String ticketCategory,
                   int quantity, BigDecimal unitPrice, String idempotencyKey,
                   Instant expiresAt, Instant createdAt) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        this.eventId = eventId;
        this.eventTitle = eventTitle;
        this.customerId = customerId;
        this.ticketCategory = (ticketCategory == null || ticketCategory.isBlank())
                ? DEFAULT_TICKET_CATEGORY : ticketCategory.trim().toUpperCase();
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.totalPrice = unitPrice.multiply(BigDecimal.valueOf(quantity));
        this.idempotencyKey = (idempotencyKey == null || idempotencyKey.isBlank())
                ? null : idempotencyKey.trim();
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    /**
     * Confirms a PENDING booking after payment validation (FR-010).
     * Returns true if transitioned to CONFIRMED, false if already CONFIRMED (idempotent).
     */
    public boolean confirm(Instant now) {
        if (status == BookingStatus.CONFIRMED) {
            return false;
        }
        if (status != BookingStatus.PENDING) {
            throw new BookingRuleException("Cannot confirm a booking in status " + status);
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw new BookingRuleException("The temporary booking hold has expired");
        }
        this.status = BookingStatus.CONFIRMED;
        this.confirmedAt = now;
        this.expiresAt = null;
        return true;
    }

    /** PENDING -> EXPIRED when payment does not arrive before expiresAt (FR-008). */
    public void expire() {
        if (status != BookingStatus.PENDING) {
            throw new BookingRuleException("Only a PENDING booking can expire, but it is " + status);
        }
        this.status = BookingStatus.EXPIRED;
    }

    /** PENDING or CONFIRMED -> CANCELLED (FR-012). */
    public void cancel() {
        if (status == BookingStatus.CANCELLED) {
            throw new BookingRuleException("The booking is already cancelled");
        }
        if (status == BookingStatus.EXPIRED) {
            throw new BookingRuleException("An expired booking cannot be cancelled");
        }
        this.status = BookingStatus.CANCELLED;
    }

    public void assignCustomerSub(String customerSub) {
        if (this.customerSub == null && customerSub != null && !customerSub.isBlank()) {
            this.customerSub = customerSub.trim();
        }
    }

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public String getEventTitle() { return eventTitle; }
    public Long getCustomerId() { return customerId; }
    public String getCustomerSub() { return customerSub; }
    public String getTicketCategory() { return ticketCategory; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getTotalPrice() { return totalPrice; }
    public BookingStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
