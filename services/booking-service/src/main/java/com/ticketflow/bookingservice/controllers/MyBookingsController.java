package com.ticketflow.bookingservice.controllers;

import com.ticketflow.bookingservice.dto.BookingResponse;
import com.ticketflow.bookingservice.dto.PageResponse;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.service.BookingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer self-service booking endpoint (FR-013, §7.2):
 * Identity is strictly extracted from the verified JWT subject — never from query parameters or headers.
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
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                service.listForCustomerSub(jwt.getSubject(), status, page, size).map(BookingResponse::from));
    }
}
