package com.ticketflow.bookingservice.audit;

import com.ticketflow.bookingservice.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN-only audit log consultation for booking operations (FR-020). */
@RestController
@RequestMapping("/api/v1/admin/bookings/audit")
public class BookingAuditController {

    private final AuditLogRepo repo;

    public BookingAuditController(AuditLogRepo repo) {
        this.repo = repo;
    }

    @GetMapping
    public PageResponse<AuditLog> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and 50");
        }
        return PageResponse.from(repo.findAll(
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"))));
    }
}
