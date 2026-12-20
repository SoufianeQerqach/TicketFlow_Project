package com.ticketflow.customerservice.dto;

import com.ticketflow.customerservice.entities.Customer;
import com.ticketflow.customerservice.entities.CustomerStatus;
import java.time.Instant;

public record CustomerResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        boolean emailNotificationsEnabled,
        boolean telegramNotificationsEnabled,
        CustomerStatus status,
        Instant createdAt) {

    public static CustomerResponse from(Customer c) {
        return new CustomerResponse(
                c.getId(),
                c.getFirstName(),
                c.getLastName(),
                c.getEmail(),
                c.getPhone(),
                c.isEmailNotificationsEnabled(),
                c.isTelegramNotificationsEnabled(),
                c.getStatus(),
                c.getCreatedAt());
    }
}
