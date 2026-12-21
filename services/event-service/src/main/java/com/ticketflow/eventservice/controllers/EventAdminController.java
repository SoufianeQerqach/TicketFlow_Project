package com.ticketflow.eventservice.controllers;

import com.ticketflow.eventservice.dto.EventResponse;
import com.ticketflow.eventservice.dto.PageResponse;
import com.ticketflow.eventservice.service.EventService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organizer / Administrator catalog endpoints (FR-004).
 * Separated from /api/v1/events so drafts and archived events are never exposed on the public route.
 */
@RestController
@RequestMapping("/api/v1/admin/events")
public class EventAdminController {

    private final EventService service;

    public EventAdminController(EventService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<EventResponse> listAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listAllForAdmin(page, size).map(EventResponse::from));
    }

    @GetMapping("/{id}")
    public EventResponse get(@PathVariable Long id) {
        return EventResponse.from(service.getForAdmin(id));
    }
}
