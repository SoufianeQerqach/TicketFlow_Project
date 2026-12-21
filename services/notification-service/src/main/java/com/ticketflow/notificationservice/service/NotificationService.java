package com.ticketflow.notificationservice.service;

import com.ticketflow.notificationservice.channel.EmailChannel;
import com.ticketflow.notificationservice.clients.CustomerClient;
import com.ticketflow.notificationservice.clients.CustomerView;
import com.ticketflow.notificationservice.entities.NotificationRequest;
import com.ticketflow.notificationservice.entities.NotificationStatus;
import com.ticketflow.notificationservice.events.SourceEnvelope;
import com.ticketflow.notificationservice.repos.NotificationRequestRepo;
import feign.FeignException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    public static final int MAX_PAGE_SIZE = 50;
    private static final String CHANNEL_EMAIL = "EMAIL";

    private final NotificationRequestRepo repo;
    private final CustomerClient customers;
    private final EmailChannel channel;
    private final Clock clock;
    private final int maxAttempts;

    public NotificationService(NotificationRequestRepo repo, CustomerClient customers, EmailChannel channel,
                               Clock clock, @Value("${ticketflow.notification.max-attempts:5}") int maxAttempts) {
        this.repo = repo;
        this.customers = customers;
        this.channel = channel;
        this.clock = clock;
        this.maxAttempts = maxAttempts;
    }

    /**
     * Turns a business event into a notification, once per event (deduplication), then tries to send it.
     * A channel failure never propagates: it only leaves the request PENDING for a bounded retry.
     */
    @Transactional
    public Optional<NotificationRequest> ingest(SourceEnvelope event) {
        if (repo.existsBySourceEventId(event.eventId())) {
            log.debug("Event {} already turned into a notification, ignored", event.eventId());
            return Optional.empty();
        }
        Optional<MessageTemplates.Message> message = MessageTemplates.render(event.eventType(), event.payload());
        if (message.isEmpty()) {
            return Optional.empty();
        }
        NotificationRequest request = repo.save(new NotificationRequest(
                event.eventId(), event.eventType(), event.payload().customerId(), CHANNEL_EMAIL,
                message.get().subject(), message.get().body(), event.correlationId(), Instant.now(clock)));
        dispatch(request);
        return Optional.of(request);
    }

    /** Periodic bounded retry of notifications that could not be delivered yet. */
    @Scheduled(fixedDelayString = "${ticketflow.notification.retry-delay-ms:30000}")
    @Transactional
    public int retryPending() {
        List<NotificationRequest> pending = repo.findTop50ByStatusOrderByCreatedAtAsc(NotificationStatus.PENDING);
        pending.forEach(this::dispatch);
        return pending.size();
    }

    private void dispatch(NotificationRequest request) {
        request.startAttempt();
        try {
            CustomerView customer = customers.get(request.getCustomerId());
            if (customer == null) {
                throw new IllegalStateException("Empty customer answer");
            }
            if (!customer.emailNotificationsEnabled() || "CLOSED".equals(customer.status())) {
                request.markSkipped("E-mail notifications disabled or account closed");
                return;
            }
            channel.send(customer.email(), request.getSubject(), request.getBody());
            request.markSent(customer.email(), Instant.now(clock));
        } catch (RuntimeException e) {
            Throwable cause = (e instanceof NoFallbackAvailableException && e.getCause() != null) ? e.getCause() : e;
            if (cause instanceof FeignException feign && feign.status() == 404) {
                request.markSkipped("Customer not found");
                return;
            }
            request.markAttemptFailed(cause.getClass().getSimpleName() + ": " + cause.getMessage(), maxAttempts);
            log.warn("Notification {} attempt {}/{} failed: {}", request.getId(), request.getAttempts(),
                    maxAttempts, request.getLastError());
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificationRequest> list(Long customerId, NotificationStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (customerId != null && status != null) {
            return repo.findByCustomerIdAndStatus(customerId, status, pageable);
        }
        if (customerId != null) {
            return repo.findByCustomerId(customerId, pageable);
        }
        if (status != null) {
            return repo.findByStatus(status, pageable);
        }
        return repo.findAll(pageable);
    }
}
