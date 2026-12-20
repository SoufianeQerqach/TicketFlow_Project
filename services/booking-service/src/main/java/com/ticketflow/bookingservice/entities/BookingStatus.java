package com.ticketflow.bookingservice.entities;

/**
 * Booking life cycle (FR-007, FR-008, FR-010, FR-012):
 * - PENDING: seats are temporarily held awaiting payment until expiresAt.
 * - CONFIRMED: payment validated; seats permanently held.
 * - EXPIRED: temporary hold elapsed before payment; seats released automatically.
 * - CANCELLED: cancelled according to policy; seats released.
 */
public enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    EXPIRED;

    /** Does a booking in this status currently hold seats? */
    public boolean holdsSeats() {
        return this == PENDING || this == CONFIRMED;
    }
}
