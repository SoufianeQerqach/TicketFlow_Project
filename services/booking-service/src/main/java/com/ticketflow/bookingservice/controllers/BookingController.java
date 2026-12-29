package com.ticketflow.bookingservice.controllers;

import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.dto.BookingResponse;
import com.ticketflow.bookingservice.dto.PageResponse;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.service.BookingService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @Valid @RequestBody BookingRequest request,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        String customerSub = jwt != null ? jwt.getSubject() : null;
        BookingResponse created = BookingResponse.from(service.book(
                request.eventId(),
                request.customerId(),
                customerSub,
                request.ticketCategory(),
                request.quantity(),
                idempotencyKey,
                correlationId));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    /** Paginated bookings, newest first, with optional customerId and status filters (§7.2). */
    @GetMapping
    public PageResponse<BookingResponse> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(customerId, status, page, size).map(BookingResponse::from));
    }

    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable Long id, Authentication auth) {
        Booking booking = service.get(id);
        assertOwnerOrAdmin(booking, auth);
        return BookingResponse.from(booking);
    }

    @PostMapping("/{id}/confirm")
    public BookingResponse confirm(
            @PathVariable Long id,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return BookingResponse.from(service.confirm(id, correlationId));
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancel(
            @PathVariable Long id,
            Authentication auth,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        assertOwnerOrAdmin(service.get(id), auth);
        return BookingResponse.from(service.cancel(id, correlationId));
    }

    private static void assertOwnerOrAdmin(Booking booking, Authentication auth) {
        if (auth == null) return;
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!isAdmin && booking.getCustomerSub() != null && !booking.getCustomerSub().equals(auth.getName())) {
            throw new AccessDeniedException("Cannot access or modify another customer's booking");
        }
    }
}
