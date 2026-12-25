package com.ticketflow.eventservice.repos;

import com.ticketflow.eventservice.entities.TicketTier;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketTierRepo extends JpaRepository<TicketTier, Long> {

    List<TicketTier> findByEventIdOrderByPriceAsc(Long eventId);

    boolean existsByEventIdAndNameIgnoreCase(Long eventId, String name);

    Optional<TicketTier> findByIdAndEventId(Long id, Long eventId);
}
