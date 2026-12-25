package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.dto.EventSalesReport;
import com.ticketflow.bookingservice.dto.SalesSummaryReport;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.entities.SeatInventory;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.repos.SeatInventoryRepo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates timestamped business reports from source booking & inventory data (FR-023).
 */
@Service
@Transactional(readOnly = true)
public class BookingReportService {

    private final BookingRepo bookings;
    private final SeatInventoryRepo inventory;
    private final Clock clock;

    public BookingReportService(BookingRepo bookings, SeatInventoryRepo inventory, Clock clock) {
        this.bookings = bookings;
        this.inventory = inventory;
        this.clock = clock;
    }

    public SalesSummaryReport globalSummary() {
        Instant now = Instant.now(clock);
        BigDecimal revenue = bookings.sumTotalPriceByStatus(BookingStatus.CONFIRMED)
                .setScale(2, RoundingMode.HALF_UP);
        return new SalesSummaryReport(
                now,
                bookings.count(),
                bookings.countByStatus(BookingStatus.PENDING),
                bookings.countByStatus(BookingStatus.CONFIRMED),
                bookings.countByStatus(BookingStatus.CANCELLED),
                bookings.countByStatus(BookingStatus.EXPIRED),
                bookings.sumQuantityByStatus(BookingStatus.CONFIRMED),
                revenue,
                inventory.count());
    }

    public EventSalesReport eventReport(Long eventId) {
        Instant now = Instant.now(clock);
        Optional<SeatInventory> inv = inventory.findById(eventId);
        int capacity = inv.map(SeatInventory::getCapacity).orElse(0);
        int held = inv.map(SeatInventory::getHeld).orElse(0);
        int remaining = Math.max(0, capacity - held);
        double occupancyRate = capacity == 0
                ? 0.0
                : BigDecimal.valueOf(held * 100.0 / capacity)
                        .setScale(2, RoundingMode.HALF_UP)
                        .doubleValue();
        BigDecimal revenue = bookings.sumTotalPriceByEventIdAndStatus(eventId, BookingStatus.CONFIRMED)
                .setScale(2, RoundingMode.HALF_UP);

        return new EventSalesReport(
                eventId,
                now,
                capacity,
                held,
                remaining,
                occupancyRate,
                bookings.countByEventId(eventId),
                bookings.countByEventIdAndStatus(eventId, BookingStatus.PENDING),
                bookings.countByEventIdAndStatus(eventId, BookingStatus.CONFIRMED),
                bookings.countByEventIdAndStatus(eventId, BookingStatus.CANCELLED),
                bookings.countByEventIdAndStatus(eventId, BookingStatus.EXPIRED),
                bookings.sumQuantityByEventIdAndStatus(eventId, BookingStatus.CONFIRMED),
                revenue);
    }
}
