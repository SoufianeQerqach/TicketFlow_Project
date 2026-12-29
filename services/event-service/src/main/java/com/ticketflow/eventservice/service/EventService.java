package com.ticketflow.eventservice.service;

import com.ticketflow.eventservice.audit.AuditService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventService {

    private final EventRepo repo;
    private final EventDomainEventProducer eventProducer;
    private final AuditService auditService;

    public EventService(EventRepo repo) {
        this(repo, null, null);
    }

    public EventService(EventRepo repo, EventDomainEventProducer eventProducer) {
        this(repo, eventProducer, null);
    }

    @Autowired
    public EventService(EventRepo repo,
                        @Autowired(required = false) EventDomainEventProducer eventProducer,
                        @Autowired(required = false) AuditService auditService) {
        this.repo = repo;
        this.eventProducer = eventProducer;
        this.auditService = auditService;
    }

    public Event create(EventRequest request) {
        return create(request, null, null);
    }

    public Event create(EventRequest request, String ownerSub, String correlationId) {
        Event event = new Event(
                request.title(),
                request.summary(),
                request.description(),
                request.category(),
                request.venue(),
                request.organizerName(),
                request.startsAt(),
                request.price(),
                request.capacity());
        event.assignOwner(ownerSub);
        Event saved = repo.save(event);
        audit("CREATE_EVENT", saved.getId(), correlationId);
        return saved;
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
        return update(id, request, null);
    }

    public Event update(Long id, EventRequest request, String correlationId) {
        Event event = getForAdmin(id);
        assertCanManage(event);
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
        audit("UPDATE_EVENT", event.getId(), correlationId);
        return event;
    }

    public Event publish(Long id) {
        return publish(id, null);
    }

    public Event publish(Long id, String correlationId) {
        Event event = getForAdmin(id);
        assertCanManage(event);
        event.publish();
        if (eventProducer != null) {
            eventProducer.sendEventPublished(event, correlationId);
        }
        audit("PUBLISH_EVENT", event.getId(), correlationId);
        return event;
    }

    public Event close(Long id) {
        return close(id, null);
    }

    public Event close(Long id, String correlationId) {
        Event event = getForAdmin(id);
        assertCanManage(event);
        event.close();
        if (eventProducer != null) {
            eventProducer.sendEventClosed(event, correlationId);
        }
        audit("CLOSE_EVENT", event.getId(), correlationId);
        return event;
    }

    public Event archive(Long id) {
        return archive(id, null);
    }

    public Event archive(Long id, String correlationId) {
        Event event = getForAdmin(id);
        assertCanManage(event);
        event.archive();
        audit("ARCHIVE_EVENT", event.getId(), correlationId);
        return event;
    }

    /** Enforces organizer ownership (FR-004, FR-006): ADMIN can manage any event; ORGANIZER only their own. */
    private void assertCanManage(Event event) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return;
        }
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (isAdmin) {
            return;
        }
        if (event.getOwnerSub() != null && !event.getOwnerSub().equals(auth.getName())) {
            throw new AccessDeniedException("Organizer cannot modify another organizer's event");
        }
    }

    private void audit(String action, Long eventId, String correlationId) {
        if (auditService != null && eventId != null) {
            auditService.record(action, "EVENT", String.valueOf(eventId), correlationId);
        }
    }
}
