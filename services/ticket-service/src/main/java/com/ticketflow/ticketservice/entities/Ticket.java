package com.ticketflow.ticketservice.entities;

import com.ticketflow.ticketservice.exceptions.TicketRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * A unique ticket. The control code is random (non-predictable) and carries NO personal data (FR-011, §3.5).
 * ISSUED -> USED (once), ISSUED -> VOID (booking cancelled).
 */
@Entity
@Table(name = "tickets")
public class Ticket {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "customer_sub", length = 100)
    private String customerSub;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "event_title", nullable = false, length = 150)
    private String eventTitle;

    @Column(name = "ticket_category", nullable = false, length = 80)
    private String ticketCategory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.ISSUED;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "used_at")
    private Instant usedAt;

    protected Ticket() {
    }

    public Ticket(Long bookingId, int sequenceNumber, Long customerId, Long eventId,
                  String eventTitle, String ticketCategory, Instant issuedAt) {
        this.code = generateCode();
        this.bookingId = bookingId;
        this.sequenceNumber = sequenceNumber;
        this.customerId = customerId;
        this.eventId = eventId;
        this.eventTitle = eventTitle;
        this.ticketCategory = ticketCategory;
        this.issuedAt = issuedAt;
    }

    /** 18 random bytes -> 24 URL-safe characters (144 bits of entropy). */
    static String generateCode() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public void use(Instant now) {
        if (status != TicketStatus.ISSUED) {
            throw new TicketRuleException("Ticket cannot be used: it is " + status);
        }
        status = TicketStatus.USED;
        usedAt = now;
    }

    /** Returns true if the ticket was really voided (a USED ticket stays USED). */
    public boolean voidTicket() {
        if (status == TicketStatus.ISSUED) {
            status = TicketStatus.VOID;
            return true;
        }
        return false;
    }

    public void assignCustomerSub(String customerSub) {
        if (this.customerSub == null && customerSub != null && !customerSub.isBlank()) {
            this.customerSub = customerSub.trim();
        }
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public Long getBookingId() { return bookingId; }
    public int getSequenceNumber() { return sequenceNumber; }
    public Long getCustomerId() { return customerId; }
    public String getCustomerSub() { return customerSub; }
    public Long getEventId() { return eventId; }
    public String getEventTitle() { return eventTitle; }
    public String getTicketCategory() { return ticketCategory; }
    public TicketStatus getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getUsedAt() { return usedAt; }
}
