package com.ticketflow.ticketservice.repos;

import com.ticketflow.ticketservice.entities.Ticket;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepo extends JpaRepository<Ticket, Long> {

    boolean existsByBookingId(Long bookingId);

    Optional<Ticket> findByCode(String code);

    List<Ticket> findByBookingId(Long bookingId);

    Page<Ticket> findByBookingId(Long bookingId, Pageable pageable);

    Page<Ticket> findByCustomerId(Long customerId, Pageable pageable);

    Page<Ticket> findByCustomerSub(String customerSub, Pageable pageable);
}
