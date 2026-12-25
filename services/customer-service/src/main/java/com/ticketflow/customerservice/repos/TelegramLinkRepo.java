package com.ticketflow.customerservice.repos;

import com.ticketflow.customerservice.entities.TelegramLink;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TelegramLinkRepo extends JpaRepository<TelegramLink, Long> {

    Optional<TelegramLink> findByLinkCode(String linkCode);

    Optional<TelegramLink> findFirstByCustomerSubAndStatusOrderByCreatedAtDesc(
            String customerSub, TelegramLink.Status status);

    List<TelegramLink> findByCustomerSubAndStatusIn(
            String customerSub, List<TelegramLink.Status> statuses);
}
