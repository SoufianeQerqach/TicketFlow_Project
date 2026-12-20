package com.ticketflow.paymentservice.repos;

import com.ticketflow.paymentservice.entities.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepo extends JpaRepository<ProcessedEvent, String> {
}
