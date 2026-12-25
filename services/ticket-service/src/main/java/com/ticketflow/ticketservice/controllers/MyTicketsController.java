package com.ticketflow.ticketservice.controllers;

import com.ticketflow.ticketservice.dto.PageResponse;
import com.ticketflow.ticketservice.dto.TicketResponse;
import com.ticketflow.ticketservice.service.TicketService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer space (FR-013): identity is strictly extracted from the verified JWT subject.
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
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listForCustomerSub(jwt.getSubject(), page, size).map(TicketResponse::from));
    }
}
