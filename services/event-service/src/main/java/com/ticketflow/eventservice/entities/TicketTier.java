package com.ticketflow.eventservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;

/** Ticket pricing tier belonging to an event (§7.1, FR-003, FR-004). */
@Entity
@Table(
        name = "ticket_tiers",
        uniqueConstraints = @UniqueConstraint(name = "uk_ticket_tiers_event_name", columnNames = {"event_id", "name"}))
public class TicketTier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TicketTier() {
    }

    public TicketTier(Long eventId, String name, BigDecimal price, int capacity, Instant createdAt) {
        this.eventId = eventId;
        this.name = name.trim().toUpperCase();
        this.price = price;
        this.capacity = capacity;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public int getCapacity() { return capacity; }
    public Instant getCreatedAt() { return createdAt; }
}
