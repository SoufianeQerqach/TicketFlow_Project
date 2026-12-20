package com.ticketflow.bookingservice.controllers;

import com.ticketflow.bookingservice.dto.BookingResponse;
import com.ticketflow.bookingservice.dto.PageResponse;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.exceptions.UnauthorizedAccessException;
import com.ticketflow.bookingservice.service.BookingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer self-service booking endpoint (FR-013, §7.2):
 * Identity is NEVER accepted from a query parameter; it must come from verified authentication context.
 */
@RestController
@RequestMapping("/api/v1/me/bookings")
public class MyBookingsController {

    private final BookingService service;

    public MyBookingsController(BookingService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<BookingResponse> listMyBookings(
            @RequestHeader(name = "X-Authenticated-Customer-Id", required = false) Long authenticatedCustomerId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (authenticatedCustomerId == null || authenticatedCustomerId <= 0) {
            throw new UnauthorizedAccessException(
                    "Authenticated customer identity is required to access /api/v1/me/bookings");
        }
        return PageResponse.from(
                service.list(authenticatedCustomerId, status, page, size).map(BookingResponse::from));
    }
}
