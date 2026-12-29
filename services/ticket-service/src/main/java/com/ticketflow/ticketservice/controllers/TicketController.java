package com.ticketflow.ticketservice.controllers;

import com.ticketflow.ticketservice.dto.PageResponse;
import com.ticketflow.ticketservice.dto.TicketResponse;
import com.ticketflow.ticketservice.dto.TicketVerification;
import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.service.TicketService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<TicketResponse> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long bookingId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(customerId, bookingId, page, size).map(TicketResponse::from));
    }

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable Long id, Authentication auth) {
        Ticket ticket = service.get(id);
        if (auth != null) {
            boolean isStaff = auth.getAuthorities().stream().anyMatch(a ->
                    "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_ORGANIZER".equals(a.getAuthority()));
            if (!isStaff && ticket.getCustomerSub() != null && !ticket.getCustomerSub().equals(auth.getName())) {
                throw new AccessDeniedException("Cannot access another customer's ticket");
            }
        }
        return TicketResponse.from(ticket);
    }

    /** Status check of a control code (no personal data in the answer). */
    @GetMapping("/verify/{code}")
    public TicketVerification verify(@PathVariable String code) {
        return TicketVerification.from(service.getByCode(code));
    }

    /** Door control: marks the ticket as used; a second scan answers 409. */
    @PostMapping("/verify/{code}/use")
    public TicketVerification use(@PathVariable String code) {
        return TicketVerification.from(service.use(code));
    }
}
