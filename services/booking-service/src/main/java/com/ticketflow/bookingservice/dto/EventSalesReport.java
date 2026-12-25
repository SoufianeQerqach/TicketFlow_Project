package com.ticketflow.bookingservice.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Timestamped per-event sales, booking and capacity report (FR-023). */
public record EventSalesReport(
        Long eventId,
        Instant generatedAt,
        int capacity,
        int heldSeats,
        int remainingSeats,
        double occupancyRatePercent,
        long totalBookings,
        long pendingBookings,
        long confirmedBookings,
        long cancelledBookings,
        long expiredBookings,
        long confirmedSeats,
        BigDecimal confirmedRevenue
) {
}
