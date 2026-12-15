package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    @Query(value = "select * from outbox_events where published_at is null order by created_at limit 100 for update skip locked", nativeQuery = true)
    List<OutboxEvent> findNextBatch();
}
