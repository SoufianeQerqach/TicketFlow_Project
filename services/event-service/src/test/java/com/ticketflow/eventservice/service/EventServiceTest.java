package com.ticketflow.eventservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.eventservice.dto.EventRequest;
import com.ticketflow.eventservice.dto.EventSearchFilter;
import com.ticketflow.eventservice.entities.Event;
import com.ticketflow.eventservice.entities.EventStatus;
import com.ticketflow.eventservice.events.EventDomainEventProducer;
import com.ticketflow.eventservice.exceptions.EventNotFoundException;
import com.ticketflow.eventservice.repos.EventRepo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    EventRepo repo;

    @Mock
    EventDomainEventProducer producer;

    EventService service;

    private final EventRequest request = new EventRequest("Concert", "Live", "Casablanca",
            Instant.now().plus(30, ChronoUnit.DAYS), new BigDecimal("150.00"), 100);

    @BeforeEach
    void setUp() {
        service = new EventService(repo, producer);
    }

    @Test
    void createSavesADraft() {
        when(repo.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        Event saved = service.create(request);

        assertThat(saved.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(saved.getTitle()).isEqualTo("Concert");
        verify(repo).save(any(Event.class));
    }

    @Test
    void getPublicRejectsDraftOrUnknownEvents() {
        when(repo.findByIdAndStatus(42L, EventStatus.PUBLISHED)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPublic(42L)).isInstanceOf(EventNotFoundException.class);
    }

    @Test
    void publishMovesTheEventToPublishedAndEmitsDomainEvent() {
        Event event = new Event("Concert", "Live", "Casablanca",
                Instant.now().plus(30, ChronoUnit.DAYS), new BigDecimal("150.00"), 100);
        when(repo.findById(1L)).thenReturn(Optional.of(event));

        assertThat(service.publish(1L, "corr-1").getStatus()).isEqualTo(EventStatus.PUBLISHED);
        verify(producer).sendEventPublished(event, "corr-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchPublishedDelegatesToSpecificationWithBoundedPagination() {
        when(repo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        EventSearchFilter filter = new EventSearchFilter("jazz", "Rabat", "MUSIC",
                null, null, new BigDecimal("50"), new BigDecimal("300"), 0, 10);

        assertThat(service.searchPublished(filter).getContent()).isEmpty();
        verify(repo).findAll(any(Specification.class), any(Pageable.class));
    }
}
