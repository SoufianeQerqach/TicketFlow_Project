package com.ticketflow.eventservice.controllers;

import com.ticketflow.eventservice.dto.EventRequest;
import com.ticketflow.eventservice.dto.EventResponse;
import com.ticketflow.eventservice.dto.EventSearchFilter;
import com.ticketflow.eventservice.dto.PageResponse;
import com.ticketflow.eventservice.service.EventService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventService service;

    public EventController(EventService service) {
        this.service = service;
    }

    /** Public catalog: PUBLISHED events only, with validated filters and bounded pagination (FR-001, FR-002, §7.2). */
    @GetMapping
    public PageResponse<EventResponse> listPublic(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) String venue,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        EventSearchFilter filter = new EventSearchFilter(
                query, venue, category, from, to, minPrice, maxPrice, page, size);
        return PageResponse.from(service.searchPublished(filter).map(EventResponse::from));
    }

    /** Public event sheet: 404 if DRAFT, CLOSED or ARCHIVED — zero draft leak (FR-003, §7.2). */
    @GetMapping("/{id}")
    public EventResponse getPublic(@PathVariable Long id) {
        return EventResponse.from(service.getPublic(id));
    }

    @PostMapping
    public ResponseEntity<EventResponse> create(
            @Valid @RequestBody EventRequest request,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        String ownerSub = jwt != null ? jwt.getSubject() : null;
        EventResponse created = EventResponse.from(service.create(request, ownerSub, correlationId));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/admin/events/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public EventResponse update(
            @PathVariable Long id,
            @Valid @RequestBody EventRequest request,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return EventResponse.from(service.update(id, request, correlationId));
    }

    @PostMapping("/{id}/publish")
    public EventResponse publish(
            @PathVariable Long id,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return EventResponse.from(service.publish(id, correlationId));
    }

    @PostMapping("/{id}/close")
    public EventResponse close(
            @PathVariable Long id,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return EventResponse.from(service.close(id, correlationId));
    }

    @PostMapping("/{id}/archive")
    public EventResponse archive(
            @PathVariable Long id,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return EventResponse.from(service.archive(id, correlationId));
    }
}
