package com.ticketflow.eventservice.service;

import com.ticketflow.eventservice.dto.TicketTierRequest;
import com.ticketflow.eventservice.entities.Event;
import com.ticketflow.eventservice.entities.TicketTier;
import com.ticketflow.eventservice.exceptions.EventNotFoundException;
import com.ticketflow.eventservice.exceptions.InvalidEventStateException;
import com.ticketflow.eventservice.repos.TicketTierRepo;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TicketTierService {

    private final EventService eventService;
    private final TicketTierRepo tierRepo;

    public TicketTierService(EventService eventService, TicketTierRepo tierRepo) {
        this.eventService = eventService;
        this.tierRepo = tierRepo;
    }

    /** Public listing: only PUBLISHED events expose their tiers (zero draft leak, FR-003). */
    @Transactional(readOnly = true)
    public List<TicketTier> listPublic(Long eventId) {
        eventService.getPublic(eventId);
        return tierRepo.findByEventIdOrderByPriceAsc(eventId);
    }

    public TicketTier addTier(Long eventId, TicketTierRequest request) {
        Event event = eventService.getForAdmin(eventId);
        String normalizedName = request.name().trim().toUpperCase();
        if (tierRepo.existsByEventIdAndNameIgnoreCase(event.getId(), normalizedName)) {
            throw new InvalidEventStateException(
                    "Ticket tier '" + normalizedName + "' already exists for event " + eventId);
        }
        return tierRepo.save(new TicketTier(
                event.getId(), normalizedName, request.price(), request.capacity(), Instant.now()));
    }

    public void deleteTier(Long eventId, Long tierId) {
        eventService.getForAdmin(eventId);
        TicketTier tier = tierRepo.findByIdAndEventId(tierId, eventId)
                .orElseThrow(() -> new EventNotFoundException(tierId));
        tierRepo.delete(tier);
    }
}
