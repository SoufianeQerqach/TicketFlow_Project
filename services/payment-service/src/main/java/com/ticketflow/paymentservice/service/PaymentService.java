package com.ticketflow.paymentservice.service;

import com.ticketflow.paymentservice.audit.AuditService;
import com.ticketflow.paymentservice.entities.PaymentAttempt;
import com.ticketflow.paymentservice.events.PaymentEventPayload;
import com.ticketflow.paymentservice.exceptions.PaymentNotFoundException;
import com.ticketflow.paymentservice.exceptions.SimulationDisabledException;
import com.ticketflow.paymentservice.gateway.PaymentGateway;
import com.ticketflow.paymentservice.gateway.SimulationScenario;
import com.ticketflow.paymentservice.outbox.OutboxService;
import com.ticketflow.paymentservice.entities.PaymentStatus;
import com.ticketflow.paymentservice.repos.PaymentAttemptRepo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PaymentService {

    public static final int MAX_PAGE_SIZE = 50;

    private final PaymentAttemptRepo repo;
    private final PaymentGateway gateway;
    private final OutboxService outbox;
    private final Clock clock;
    private final AuditService audit;
    private final boolean simulationEnabled;
    private final String currency;
    private final String succeededTopic;
    private final String failedTopic;
    private final String refundedTopic;

    @Autowired
    public PaymentService(
            PaymentAttemptRepo repo, PaymentGateway gateway, OutboxService outbox, Clock clock,
            @Autowired(required = false) AuditService audit,
            @Value("${ticketflow.payment.simulation-enabled:true}") boolean simulationEnabled,
            @Value("${ticketflow.payment.currency:MAD}") String currency,
            @Value("${ticketflow.kafka.topics.payment-succeeded:ticketflow.payment.succeeded}") String succeededTopic,
            @Value("${ticketflow.kafka.topics.payment-failed:ticketflow.payment.failed}") String failedTopic,
            @Value("${ticketflow.kafka.topics.payment-refunded:ticketflow.payment.refunded}") String refundedTopic) {
        this.repo = repo;
        this.gateway = gateway;
        this.outbox = outbox;
        this.clock = clock;
        this.audit = audit;
        this.simulationEnabled = simulationEnabled;
        this.currency = currency;
        this.succeededTopic = succeededTopic;
        this.failedTopic = failedTopic;
        this.refundedTopic = refundedTopic;
    }

    /** One payment attempt per booking: re-delivery of BookingCreated returns the existing one. */
    public PaymentAttempt createForBooking(Long bookingId, Long customerId, BigDecimal amount) {
        return repo.findByBookingId(bookingId).orElseGet(() -> repo.save(new PaymentAttempt(
                bookingId, customerId, amount, currency, gateway.providerName(), Instant.now(clock))));
    }

    /** Demo-only (§7.2): refused when simulation is disabled. Repeating a scenario is idempotent. */
    public PaymentAttempt simulate(Long id, SimulationScenario scenario, String correlationId) {
        if (!simulationEnabled) {
            throw new SimulationDisabledException();
        }
        PaymentAttempt attempt = get(id);
        Instant now = Instant.now(clock);
        PaymentGateway.GatewayResult result = gateway.charge(attempt, scenario);
        switch (result.outcome()) {
            case APPROVED -> {
                if (attempt.markSucceeded(now)) {
                    publish("PaymentSucceeded", succeededTopic, attempt, correlationId);
                }
            }
            case DECLINED -> {
                if (attempt.markFailed(result.reason(), now)) {
                    publish("PaymentFailed", failedTopic, attempt, correlationId);
                }
            }
            case CANCELLED -> {
                if (attempt.markCancelled(result.reason(), now)) {
                    publish("PaymentFailed", failedTopic, attempt, correlationId);
                }
            }
        }
        if (audit != null) {
            audit.record("PAYMENT_SIMULATED_" + scenario.name(), "PAYMENT", String.valueOf(attempt.getId()), correlationId);
        }
        return attempt;
    }

    public PaymentAttempt refund(Long id, String correlationId) {
        PaymentAttempt attempt = get(id);
        if (attempt.markRefunded(Instant.now(clock))) {
            publish("PaymentRefunded", refundedTopic, attempt, correlationId);
            if (audit != null) {
                audit.record("PAYMENT_REFUNDED", "PAYMENT", String.valueOf(attempt.getId()), correlationId);
            }
        }
        return attempt;
    }

    /** BookingCancelled: refund a paid booking, silently cancel an unpaid one (FR-012). */
    public void onBookingCancelled(Long bookingId, String correlationId) {
        repo.findByBookingId(bookingId).ifPresent(attempt -> {
            Instant now = Instant.now(clock);
            if (attempt.getStatus() == PaymentStatus.SUCCEEDED) {
                attempt.markRefunded(now);
                publish("PaymentRefunded", refundedTopic, attempt, correlationId);
            } else if (attempt.getStatus() == PaymentStatus.PENDING
                    || attempt.getStatus() == PaymentStatus.FAILED) {
                attempt.markCancelled("BOOKING_CANCELLED", now);
            }
        });
    }

    /** BookingExpired: an unpaid attempt can no longer succeed. */
    public void onBookingExpired(Long bookingId) {
        repo.findByBookingId(bookingId).ifPresent(attempt -> {
            if (attempt.getStatus() == PaymentStatus.PENDING || attempt.getStatus() == PaymentStatus.FAILED) {
                attempt.markCancelled("BOOKING_EXPIRED", Instant.now(clock));
            }
        });
    }

    @Transactional(readOnly = true)
    public PaymentAttempt get(Long id) {
        return repo.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public PaymentAttempt getByBookingId(Long bookingId) {
        return repo.findByBookingId(bookingId).orElseThrow(() -> new PaymentNotFoundException(bookingId));
    }

    @Transactional(readOnly = true)
    public Page<PaymentAttempt> list(Long bookingId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return bookingId == null ? repo.findAll(pageable) : repo.findByBookingId(bookingId, pageable);
    }

    private void publish(String eventType, String topic, PaymentAttempt attempt, String correlationId) {
        outbox.enqueue(eventType, topic, "payment-" + attempt.getId(), correlationId,
                new PaymentEventPayload(attempt.getId(), attempt.getBookingId(), attempt.getCustomerId(),
                        attempt.getAmount(), attempt.getCurrency(), attempt.getStatus().name(),
                        attempt.getFailureReason()));
    }
}
