package com.ticketflow.notificationservice.entities;

public enum NotificationStatus {
    /** Waiting for a (re)try. */
    PENDING,
    SENT,
    /** Attempts exhausted: observable, never blocks a booking or a payment. */
    FAILED,
    /** Not sent on purpose (preferences, closed account...). */
    SKIPPED
}
