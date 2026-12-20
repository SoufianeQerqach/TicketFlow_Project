package com.ticketflow.notificationservice.clients;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Our own small view of customer-service's contract: address, preferences and account state. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerView(Long id, String email, boolean emailNotificationsEnabled, String status) {
}
