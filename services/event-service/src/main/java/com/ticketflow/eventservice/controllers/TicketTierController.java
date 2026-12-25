package com.ticketflow.eventservice.controllers;

import com.ticketflow.eventservice.dto.TicketTierRequest;
import com.ticketflow.eventservice.dto.TicketTierResponse;
import com.ticketflow.eventservice.service.TicketTierService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/events/{eventId}/tiers")
public class TicketTierController {

    private final TicketTierService service;

    public TicketTierController(TicketTierService service) {
        this.service = service;
    }

    @GetMapping
    public List<TicketTierResponse> listPublic(@PathVariable Long eventId) {
        return service.listPublic(eventId).stream().map(TicketTierResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<TicketTierResponse> create(
            @PathVariable Long eventId,
            @Valid @RequestBody TicketTierRequest request) {
        TicketTierResponse created = TicketTierResponse.from(service.addTier(eventId, request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @DeleteMapping("/{tierId}")
    public ResponseEntity<Void> delete(@PathVariable Long eventId, @PathVariable Long tierId) {
        service.deleteTier(eventId, tierId);
        return ResponseEntity.noContent().build();
    }
}
