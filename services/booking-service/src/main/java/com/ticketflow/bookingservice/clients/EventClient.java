package com.ticketflow.bookingservice.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Declarative HTTP client calling event-service's versioned public contract (§7.2).
 */
@FeignClient(name = "event-service", url = "${ticketflow.clients.event-service.url:}")
public interface EventClient {

    @GetMapping("/api/v1/events/{id}")
    EventView get(@PathVariable("id") Long id);

    default EventView getById(Long id) {
        return get(id);
    }
}
