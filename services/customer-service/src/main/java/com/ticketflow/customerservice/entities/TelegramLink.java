package com.ticketflow.customerservice.entities;

import com.ticketflow.customerservice.exceptions.CustomerStateException;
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
 * Short-lived, single-use, revocable Telegram account link (FR-017).
 * Initiated only from an authenticated TicketFlow session; Telegram alone never proves identity.
 */
@Entity
@Table(name = "telegram_links")
public class TelegramLink {

    public enum Status {
        PENDING,
        LINKED,
        REVOKED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_sub", nullable = false, length = 100)
    private String customerSub;

    @Column(name = "link_code", nullable = false, unique = true, length = 32)
    private String linkCode;

    @Column(name = "telegram_chat_id", length = 64)
    private String telegramChatId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "linked_at")
    private Instant linkedAt;

    protected TelegramLink() {
    }

    public TelegramLink(String customerSub, String linkCode, Instant expiresAt, Instant createdAt) {
        this.customerSub = customerSub;
        this.linkCode = linkCode;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.status = Status.PENDING;
    }

    public void confirm(String chatId, Instant now) {
        if (status != Status.PENDING) {
            throw new CustomerStateException("Telegram link code has already been used or revoked");
        }
        if (!expiresAt.isAfter(now)) {
            throw new CustomerStateException("Telegram link code has expired");
        }
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("telegramChatId is required");
        }
        this.telegramChatId = chatId.trim();
        this.status = Status.LINKED;
        this.linkedAt = now;
    }

    public void revoke() {
        this.status = Status.REVOKED;
    }

    public Long getId() { return id; }
    public String getCustomerSub() { return customerSub; }
    public String getLinkCode() { return linkCode; }
    public String getTelegramChatId() { return telegramChatId; }
    public Status getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLinkedAt() { return linkedAt; }
}
