package com.ticketflow.customerservice.dto;

public record NotificationPreferencesRequest(
        boolean emailNotificationsEnabled,
        boolean telegramNotificationsEnabled) {
}
