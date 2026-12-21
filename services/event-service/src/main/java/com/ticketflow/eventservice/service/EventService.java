package com.ticketflow.eventservice.service;

import com.ticketflow.eventservice.dto.EventRequest;
import com.ticketflow.eventservice.dto.EventSearchFilter;
import com.ticketflow.eventservice.entities.Event;
import com.ticketflow.eventservice.entities.EventStatus;
import com.ticketflow.eventservice.events.EventDomainEventProducer;
import com.ticketflow.eventservice.exceptions.EventNotFoundException;
import com.ticketflow.eventservice.repos.EventRepo;
import com.ticketflow.eventservice.repos.EventSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventService {

    private final EventRepo repo;
    private final EventDomainEventProducer eventProducer;

    public EventService(EventRepo repo) {
        this(repo, null);
    }

    @Autowired
    public EventService(EventRepo repo,
                        @Autowired(required = false) EventDomainEventProducer eventProducer) {
        this.repo = repo;
        this.eventProducer = eventProducer;
    }

    public Event create(EventRequest request) {
        return repo.save(new Event(
                request.title(),
                request.summary(),
                request.description(),
                request.category(),
                request.venue(),
                request.organizerName(),
                request.startsAt(),
                request.price(),
                request.capacity()));
    }

    /** Internal/admin lookup: returns the event regardless of status (DRAFT, PUBLISHED, CLOSED, ARCHIVED). */
    @Transactional(readOnly = true)
    public Event getForAdmin(Long id) {
        return repo.findById(id).orElseThrow(() -> new EventNotFoundException(id));
    }

    /**
     * Public lookup (FR-003, §7.2): NEVER exposes drafts or archived events.
     * Returns 404 unless the event is PUBLISHED.
     */
    @Transactional(readOnly = true)
    public Event getPublic(Long id) {
        return repo.findByIdAndStatus(id, EventStatus.PUBLISHED)
                .orElseThrow(() -> new EventNotFoundException(id));
    }

    /** Paginated and filtered public catalog: PUBLISHED events only, ordered by startsAt ASC (FR-001, FR-002). */
    @Transactional(readOnly = true)
    public Page<Event> searchPublished(EventSearchFilter filter) {
        Pageable pageable = PageRequest.of(
                filter.page(),
                filter.size(),
                Sort.by(Sort.Direction.ASC, "startsAt").and(Sort.by(Sort.Direction.ASC, "id")));
        return repo.findAll(EventSpecifications.publicCatalog(filter), pageable);
    }

    /** Paginated admin listing across all statuses. */
    @Transactional(readOnly = true)
    public Page<Event> listAllForAdmin(int page, int size) {
        if (page < 0 || size < 1 || size > EventSearchFilter.MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid pagination parameters");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repo.findAll(pageable);
    }

    public Event update(Long id, EventRequest request) {
        Event event = getForAdmin(id);
        event.update(
                request.title(),
                request.summary(),
                request.description(),
                request.category(),
                request.venue(),
                request.organizerName(),
                request.startsAt(),
                request.price(),
                request.capacity());
        return event;
    }

    public Event publish(Long id) {
        return publish(id, null);
    }

    public Event publish(Long id, String correlationId) {
        Event event = getForAdmin(id);
        event.publish();
        if (eventProducer != null) {
            eventProducer.sendEventPublished(event, correlationId);
        }
        return event;
    }

    public Event close(Long id) {
        return close(id, null);
    }

    public Event close(Long id, String correlationId) {
        Event event = getForAdmin(id);
        event.close();
        if (eventProducer != null) {
            eventProducer.sendEventClosed(event, correlationId);
        }
        return event;
    }

    public Event archive(Long id) {
        Event event = getForAdmin(id);
        event.archive();
        return event;
    }
}
