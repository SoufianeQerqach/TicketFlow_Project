package com.ticketflow.eventservice.entities;

import com.ticketflow.eventservice.exceptions.InvalidEventStateException;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // required by JPA
public class Event {

    public static final String DEFAULT_CATEGORY = "GENERAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 300)
    private String summary;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false, length = 80)
    private String category = DEFAULT_CATEGORY;

    @Column(nullable = false)
    private String venue;

    @Column(name = "organizer_name", length = 150)
    private String organizerName;

    @Column(name = "owner_sub", length = 100)
    private String ownerSub;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private int capacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status = EventStatus.DRAFT;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Backwards-compatible constructor: starts as DRAFT with GENERAL category. */
    public Event(String title, String description, String venue, Instant startsAt,
                 BigDecimal price, int capacity) {
        this(title, null, description, DEFAULT_CATEGORY, venue, null, startsAt, price, capacity);
    }

    /** Full constructor: a new event always starts as a DRAFT. */
    public Event(String title, String summary, String description, String category,
                 String venue, String organizerName, Instant startsAt,
                 BigDecimal price, int capacity) {
        this.title = title;
        this.summary = normalizeOptional(summary);
        this.description = description;
        this.category = normalizeCategory(category);
        this.venue = venue;
        this.organizerName = normalizeOptional(organizerName);
        this.startsAt = startsAt;
        this.price = price;
        this.capacity = capacity;
    }

    public void update(String title, String description, String venue, Instant startsAt,
                       BigDecimal price, int capacity) {
        update(title, this.summary, description, this.category, venue, this.organizerName,
                startsAt, price, capacity);
    }

    /**
     * Business rules on update (FR-004):
     * - CLOSED or ARCHIVED events cannot be modified;
     * - once PUBLISHED, capacity can only grow (seats may already be sold).
     */
    public void update(String title, String summary, String description, String category,
                       String venue, String organizerName, Instant startsAt,
                       BigDecimal price, int capacity) {
        if (status == EventStatus.CLOSED || status == EventStatus.ARCHIVED) {
            throw new InvalidEventStateException("A " + status + " event cannot be modified");
        }
        if (status == EventStatus.PUBLISHED && capacity < this.capacity) {
            throw new InvalidEventStateException(
                    "The capacity of a published event cannot be lowered (" + this.capacity + " -> " + capacity + ")");
        }
        this.title = title;
        this.summary = normalizeOptional(summary);
        this.description = description;
        this.category = normalizeCategory(category);
        this.venue = venue;
        this.organizerName = normalizeOptional(organizerName);
        this.startsAt = startsAt;
        this.price = price;
        this.capacity = capacity;
    }

    public void assignOwner(String ownerSub) {
        if (this.ownerSub == null && ownerSub != null && !ownerSub.isBlank()) {
            this.ownerSub = ownerSub.trim();
        }
    }

    /** DRAFT -> PUBLISHED. */
    public void publish() {
        if (status != EventStatus.DRAFT) {
            throw new InvalidEventStateException("Only a DRAFT event can be published, but it is " + status);
        }
        status = EventStatus.PUBLISHED;
    }

    /** PUBLISHED -> CLOSED. */
    public void close() {
        if (status != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException("Only a PUBLISHED event can be closed, but it is " + status);
        }
        status = EventStatus.CLOSED;
    }

    /** DRAFT or CLOSED -> ARCHIVED (FR-004). A PUBLISHED event must be closed first. */
    public void archive() {
        if (status != EventStatus.DRAFT && status != EventStatus.CLOSED) {
            throw new InvalidEventStateException(
                    "Only a DRAFT or CLOSED event can be archived, but it is " + status);
        }
        status = EventStatus.ARCHIVED;
    }

    private static String normalizeCategory(String category) {
        return (category == null || category.isBlank()) ? DEFAULT_CATEGORY : category.trim().toUpperCase();
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
