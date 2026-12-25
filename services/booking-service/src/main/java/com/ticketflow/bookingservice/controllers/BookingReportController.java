package com.ticketflow.bookingservice.controllers;

import com.ticketflow.bookingservice.dto.EventSalesReport;
import com.ticketflow.bookingservice.dto.SalesSummaryReport;
import com.ticketflow.bookingservice.service.BookingReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Business reports derived from booking-service source data (FR-023). */
@RestController
@RequestMapping("/api/v1/admin/reports")
public class BookingReportController {

    private final BookingReportService reportService;

    public BookingReportController(BookingReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/summary")
    public SalesSummaryReport globalSummary() {
        return reportService.globalSummary();
    }

    @GetMapping("/events/{eventId}")
    public EventSalesReport eventReport(@PathVariable Long eventId) {
        return reportService.eventReport(eventId);
    }
}
