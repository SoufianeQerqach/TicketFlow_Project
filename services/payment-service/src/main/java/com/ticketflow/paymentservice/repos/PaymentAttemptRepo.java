package com.ticketflow.paymentservice.repos;

import com.ticketflow.paymentservice.entities.PaymentAttempt;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepo extends JpaRepository<PaymentAttempt, Long> {

    Optional<PaymentAttempt> findByBookingId(Long bookingId);

    Page<PaymentAttempt> findByBookingId(Long bookingId, Pageable pageable);
}
