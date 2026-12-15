package com.revocart.orderfulfillment.repository;
import com.revocart.orderfulfillment.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {}
