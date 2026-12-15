package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.ProcessedEvent;
import com.revocart.pricingcheckout.entity.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {}
