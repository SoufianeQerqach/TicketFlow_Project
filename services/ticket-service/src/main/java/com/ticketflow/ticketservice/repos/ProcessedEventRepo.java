package com.ticketflow.ticketservice.repos;

import com.ticketflow.ticketservice.entities.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepo extends JpaRepository<ProcessedEvent, String> {
}
