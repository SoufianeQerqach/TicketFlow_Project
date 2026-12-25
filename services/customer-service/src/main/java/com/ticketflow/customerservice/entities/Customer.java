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

@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", unique = true, length = 100)
    private String externalId;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(length = 40)
    private String phone;

    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = true;

    @Column(name = "telegram_notifications_enabled", nullable = false)
    private boolean telegramNotificationsEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CustomerStatus status = CustomerStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Customer() {
        // required by JPA
    }

    public Customer(String firstName, String lastName, String email, String phone) {
        this(null, firstName, lastName, email, phone);
    }

    public Customer(String externalId, String firstName, String lastName, String email, String phone) {
        this.externalId = externalId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
    }

    public void update(String firstName, String lastName, String email, String phone) {
        ensureActive();
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
    }

    public void updatePreferences(boolean emailNotifications, boolean telegramNotifications) {
        ensureActive();
        this.emailNotificationsEnabled = emailNotifications;
        this.telegramNotificationsEnabled = telegramNotifications;
    }

    public void closeAccount() {
        ensureActive();
        this.status = CustomerStatus.CLOSED;
        this.emailNotificationsEnabled = false;
        this.telegramNotificationsEnabled = false;
    }

    private void ensureActive() {
        if (status == CustomerStatus.CLOSED) {
            throw new CustomerStateException("Customer account is closed and cannot be modified");
        }
    }

    public Long getId() { return id; }
    public String getExternalId() { return externalId; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public boolean isEmailNotificationsEnabled() { return emailNotificationsEnabled; }
    public boolean isTelegramNotificationsEnabled() { return telegramNotificationsEnabled; }
    public CustomerStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
