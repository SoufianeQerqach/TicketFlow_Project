package com.ticketflow.bookingservice.repos;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepo extends JpaRepository<Booking, Long> {

    Optional<Booking> findByIdempotencyKey(String idempotencyKey);

    Page<Booking> findByCustomerId(Long customerId, Pageable pageable);

    Page<Booking> findByCustomerSub(String customerSub, Pageable pageable);

    Page<Booking> findByCustomerSubAndStatus(String customerSub, BookingStatus status, Pageable pageable);

    Page<Booking> findByCustomerIdAndStatus(Long customerId, BookingStatus status, Pageable pageable);

    Page<Booking> findByStatus(BookingStatus status, Pageable pageable);

    List<Booking> findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            BookingStatus status, Instant cutoff);

    long countByStatus(BookingStatus status);

    long countByEventId(Long eventId);

    long countByEventIdAndStatus(Long eventId, BookingStatus status);

    @Query("select coalesce(sum(b.quantity), 0) from Booking b where b.status = :status")
    long sumQuantityByStatus(@Param("status") BookingStatus status);

    @Query("select coalesce(sum(b.totalPrice), 0) from Booking b where b.status = :status")
    BigDecimal sumTotalPriceByStatus(@Param("status") BookingStatus status);

    @Query("select coalesce(sum(b.quantity), 0) from Booking b where b.eventId = :eventId and b.status = :status")
    long sumQuantityByEventIdAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);

    @Query("select coalesce(sum(b.totalPrice), 0) from Booking b where b.eventId = :eventId and b.status = :status")
    BigDecimal sumTotalPriceByEventIdAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);
}
