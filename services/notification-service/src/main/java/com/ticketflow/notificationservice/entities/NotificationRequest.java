package com.ticketflow.notificationservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One notification to send. {@code sourceEventId} is unique: the same Kafka event never produces
 * two notifications (deduplication, FR-014).
 */
@Entity
@Table(name = "notification_requests")
public class NotificationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_event_id", nullable = false, unique = true, length = 64)
    private String sourceEventId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(nullable = false, length = 20)
    private String channel;

    @Column(length = 255)
    private String recipient;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, length = 1000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 300)
    private String lastError;

    @Column(name = "correlation_id", length = 80)
    private String correlationId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected NotificationRequest() {
    }

    public NotificationRequest(String sourceEventId, String eventType, Long customerId, String channel,
                               String subject, String body, String correlationId, Instant createdAt) {
        this.sourceEventId = sourceEventId;
        this.eventType = eventType;
        this.customerId = customerId;
        this.channel = channel;
        this.subject = truncate(subject, 200);
        this.body = truncate(body, 1000);
        this.correlationId = correlationId;
        this.createdAt = createdAt;
    }

    public void startAttempt() {
        attempts++;
    }

    public void markSent(String recipient, Instant now) {
        this.recipient = recipient;
        this.status = NotificationStatus.SENT;
        this.sentAt = now;
        this.lastError = null;
    }

    public void markSkipped(String reason) {
        this.status = NotificationStatus.SKIPPED;
        this.lastError = truncate(reason, 300);
    }

    /** Bounded retries: FAILED once {@code maxAttempts} attempts have been made. */
    public void markAttemptFailed(String error, int maxAttempts) {
        this.lastError = truncate(error, 300);
        this.status = attempts >= maxAttempts ? NotificationStatus.FAILED : NotificationStatus.PENDING;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public Long getId() { return id; }
    public String getSourceEventId() { return sourceEventId; }
    public String getEventType() { return eventType; }
    public Long getCustomerId() { return customerId; }
    public String getChannel() { return channel; }
    public String getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public NotificationStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
}
