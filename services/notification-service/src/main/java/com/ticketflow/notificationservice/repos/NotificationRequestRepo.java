package com.ticketflow.notificationservice.repos;

import com.ticketflow.notificationservice.entities.NotificationRequest;
import com.ticketflow.notificationservice.entities.NotificationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRequestRepo extends JpaRepository<NotificationRequest, Long> {

    boolean existsBySourceEventId(String sourceEventId);

    Optional<NotificationRequest> findBySourceEventId(String sourceEventId);

    List<NotificationRequest> findTop50ByStatusOrderByCreatedAtAsc(NotificationStatus status);

    Page<NotificationRequest> findByCustomerId(Long customerId, Pageable pageable);

    Page<NotificationRequest> findByStatus(NotificationStatus status, Pageable pageable);

    Page<NotificationRequest> findByCustomerIdAndStatus(Long customerId, NotificationStatus status, Pageable pageable);
}
