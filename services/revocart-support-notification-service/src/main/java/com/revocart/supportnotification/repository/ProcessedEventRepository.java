package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEvent.ProcessedEventId> {
    boolean existsById(ProcessedEvent.ProcessedEventId id);
}