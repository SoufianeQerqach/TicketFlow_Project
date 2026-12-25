package com.ticketflow.bookingservice.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Timestamped platform-wide sales and booking summary derived from booking-service (FR-023). */
public record SalesSummaryReport(
        Instant generatedAt,
        long totalBookings,
        long pendingBookings,
        long confirmedBookings,
        long cancelledBookings,
        long expiredBookings,
        long confirmedSeats,
        BigDecimal confirmedRevenue,
        long trackedEvents
) {
}
