package com.revocart.payment.repository;
import com.revocart.payment.entity.OutboxEvent; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface OutboxEventRepository extends JpaRepository<OutboxEvent,UUID> { List<OutboxEvent> findTop100ByPublishedAtIsNullOrderByCreatedAtAsc(); }
