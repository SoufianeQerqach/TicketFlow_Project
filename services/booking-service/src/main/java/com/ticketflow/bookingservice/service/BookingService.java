package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.audit.AuditService;
import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.events.BookingEventProducer;
import com.ticketflow.bookingservice.exceptions.BookingRuleException;
import com.ticketflow.bookingservice.exceptions.ResourceNotFoundException;
import com.ticketflow.bookingservice.exceptions.UpstreamUnavailableException;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.repos.SeatInventoryRepo;
import feign.FeignException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Remote calls (event-service) execute BEFORE the local database transaction so a slow upstream
 * never holds a JDBC connection. Seat reservation, booking persistence and outbox event recording
 * happen atomically inside the same local transaction.
 */
@Service
public class BookingService {

    public static final int MAX_PAGE_SIZE = 50;
    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final EventClient events;
    private final BookingRepo bookings;
    private final SeatInventoryRepo inventory;
    private final SeatInventoryInitializer initializer;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final BookingEventProducer eventProducer;
    private final AuditService audit;
    private final Duration holdDuration;

    @Autowired
    public BookingService(
            EventClient events,
            BookingRepo bookings,
            SeatInventoryRepo inventory,
            SeatInventoryInitializer initializer,
            TransactionTemplate tx,
            Clock clock,
            @Autowired(required = false) BookingEventProducer eventProducer,
            @Autowired(required = false) AuditService audit,
            @Value("${ticketflow.booking.hold-duration:15m}") Duration holdDuration) {
        this.events = events;
        this.bookings = bookings;
        this.inventory = inventory;
        this.initializer = initializer;
        this.tx = tx;
        this.clock = clock;
        this.eventProducer = eventProducer;
        this.audit = audit;
        this.holdDuration = holdDuration;
    }

    /** Validates an event by calling event-service via OpenFeign. */
    public EventView validateEvent(Long eventId) {
        return fetchEvent(eventId);
    }

    public Booking book(Long eventId, Long customerId, int quantity) {
        return book(eventId, customerId, null, quantity, null, null);
    }

    /**
     * Books {@code quantity} seats of an event for a customer with idempotency, price snapshot,
     * temporary hold TTL and BookingCreated outbox event (FR-007, FR-008, §7.2, §7.3).
     */
    public Booking book(Long eventId, Long customerId, String ticketCategory,
                        int quantity, String idempotencyKey, String correlationId) {
        return book(eventId, customerId, null, ticketCategory, quantity, idempotencyKey, correlationId);
    }

    public Booking book(Long eventId, Long customerId, String customerSub, String ticketCategory,
                        int quantity, String idempotencyKey, String correlationId) {
        String normalizedKey = (idempotencyKey == null || idempotencyKey.isBlank())
                ? null : idempotencyKey.trim();

        if (normalizedKey != null) {
            Optional<Booking> existing = bookings.findByIdempotencyKey(normalizedKey);
            if (existing.isPresent()) {
                return verifyIdempotentReplay(existing.get(), eventId, customerId, quantity);
            }
        }

        EventView event = fetchEvent(eventId);
        Instant now = Instant.now(clock);
        if (!"PUBLISHED".equals(event.status())) {
            throw new BookingRuleException("The event is not open for booking");
        }
        if (!event.startsAt().isAfter(now)) {
            throw new BookingRuleException("The event has already started");
        }

        try {
            initializer.ensureExists(eventId, event.capacity());
        } catch (DataAccessException concurrentCreation) {
            // another request created the counter first
        }

        return tx.execute(status -> {
            if (normalizedKey != null) {
                Optional<Booking> raceExisting = bookings.findByIdempotencyKey(normalizedKey);
                if (raceExisting.isPresent()) {
                    return verifyIdempotentReplay(raceExisting.get(), eventId, customerId, quantity);
                }
            }
            if (inventory.reserve(eventId, quantity, event.capacity()) == 0) {
                throw new BookingRuleException("Not enough seats left for this event");
            }
            Instant createdAt = Instant.now(clock);
            Instant expiresAt = createdAt.plus(holdDuration);
            Booking booking = new Booking(
                    eventId,
                    event.title(),
                    customerId,
                    ticketCategory,
                    quantity,
                    event.price(),
                    normalizedKey,
                    expiresAt,
                    createdAt);
            booking.assignCustomerSub(customerSub);
            Booking saved = bookings.save(booking);
            if (eventProducer != null) {
                eventProducer.recordBookingCreated(saved, correlationId);
            }
            return saved;
        });
    }

    /**
     * Confirms a PENDING booking once payment is validated (FR-010).
     * Idempotent if already CONFIRMED; emits BookingConfirmed only on the first transition.
     */
    public Booking confirm(Long id, String correlationId) {
        return tx.execute(status -> {
            Booking booking = get(id);
            boolean transitioned = booking.confirm(Instant.now(clock));
            Booking saved = bookings.save(booking);
            if (transitioned && eventProducer != null) {
                eventProducer.recordBookingConfirmed(saved, correlationId);
            }
            if (transitioned && audit != null) {
                audit.record("BOOKING_CONFIRMED", "BOOKING", String.valueOf(saved.getId()), correlationId);
            }
            return saved;
        });
    }

    /** Cancels a booking, releases its seats and records BookingCancelled (FR-012). */
    public Booking cancel(Long id) {
        return cancel(id, null);
    }

    public Booking cancel(Long id, String correlationId) {
        return tx.execute(status -> {
            Booking booking = get(id);
            booking.cancel();
            inventory.release(booking.getEventId(), booking.getQuantity());
            Booking saved = bookings.save(booking);
            if (eventProducer != null) {
                eventProducer.recordBookingCancelled(saved, correlationId);
            }
            if (audit != null) {
                audit.record("BOOKING_CANCELLED", "BOOKING", String.valueOf(saved.getId()), correlationId);
            }
            return saved;
        });
    }

    /**
     * Automatically expires overdue PENDING bookings, returns their held seats to SeatInventory
     * and records BookingExpired events (FR-008).
     */
    @Scheduled(fixedDelayString = "${ticketflow.booking.expiration-check-ms:30000}")
    public int expireOverdueBookings() {
        Instant now = Instant.now(clock);
        List<Booking> overdue = bookings.findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
                BookingStatus.PENDING, now);
        int expiredCount = 0;
        for (Booking candidate : overdue) {
            Boolean didExpire = tx.execute(status -> {
                Booking fresh = bookings.findById(candidate.getId()).orElse(null);
                if (fresh == null || fresh.getStatus() != BookingStatus.PENDING) {
                    return false;
                }
                if (fresh.getExpiresAt() == null || fresh.getExpiresAt().isAfter(now)) {
                    return false;
                }
                fresh.expire();
                inventory.release(fresh.getEventId(), fresh.getQuantity());
                Booking saved = bookings.save(fresh);
                if (eventProducer != null) {
                    eventProducer.recordBookingExpired(saved, null);
                }
                return true;
            });
            if (Boolean.TRUE.equals(didExpire)) {
                expiredCount++;
            }
        }
        if (expiredCount > 0) {
            log.info("Expired {} overdue temporary booking(s) and released their seats", expiredCount);
        }
        return expiredCount;
    }

    public Booking get(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking " + id + " not found"));
    }

    /** Strictly scoped listing for the authenticated JWT subject (FR-013, §7.2). */
    public Page<Booking> listForCustomerSub(String customerSub, BookingStatus statusFilter, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return statusFilter == null
                ? bookings.findByCustomerSub(customerSub, pageable)
                : bookings.findByCustomerSubAndStatus(customerSub, statusFilter, pageable);
    }

    /** Bounded paginated listing, newest first (§7.2). */
    public Page<Booking> list(Long customerId, BookingStatus statusFilter, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        if (customerId != null && statusFilter != null) {
            return bookings.findByCustomerIdAndStatus(customerId, statusFilter, pageable);
        }
        if (customerId != null) {
            return bookings.findByCustomerId(customerId, pageable);
        }
        if (statusFilter != null) {
            return bookings.findByStatus(statusFilter, pageable);
        }
        return bookings.findAll(pageable);
    }

    private Booking verifyIdempotentReplay(Booking existing, Long eventId, Long customerId, int quantity) {
        if (!Objects.equals(existing.getEventId(), eventId)
                || !Objects.equals(existing.getCustomerId(), customerId)
                || existing.getQuantity() != quantity) {
            throw new BookingRuleException(
                    "Idempotency-Key was already used with different booking parameters");
        }
        return existing;
    }

    private EventView fetchEvent(Long eventId) {
        try {
            return events.get(eventId);
        } catch (RuntimeException e) {
            Throwable cause = (e instanceof NoFallbackAvailableException && e.getCause() != null)
                    ? e.getCause() : e;
            if (cause instanceof FeignException feign && feign.status() == 404) {
                throw new ResourceNotFoundException("Event " + eventId + " not found");
            }
            throw new UpstreamUnavailableException("event service", cause);
        }
    }
}
