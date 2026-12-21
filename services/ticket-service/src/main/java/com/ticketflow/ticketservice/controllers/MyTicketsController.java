package com.ticketflow.ticketservice.controllers;

import com.ticketflow.ticketservice.dto.PageResponse;
import com.ticketflow.ticketservice.dto.TicketResponse;
import com.ticketflow.ticketservice.exceptions.UnauthorizedAccessException;
import com.ticketflow.ticketservice.service.TicketService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer space (FR-013): identity is never taken from a query parameter. Until Keycloak (security
 * sprint) the Gateway/JWT filter will inject X-Authenticated-Customer-Id.
 */
@RestController
@RequestMapping("/api/v1/me/tickets")
public class MyTicketsController {

    private final TicketService service;

    public MyTicketsController(TicketService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<TicketResponse> mine(
            @RequestHeader(name = "X-Authenticated-Customer-Id", required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (customerId == null || customerId <= 0) {
            throw new UnauthorizedAccessException("Authenticated customer identity is required");
        }
        return PageResponse.from(service.list(customerId, null, page, size).map(TicketResponse::from));
    }
}
