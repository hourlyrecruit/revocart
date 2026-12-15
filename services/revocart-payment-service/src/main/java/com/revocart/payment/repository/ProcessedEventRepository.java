package com.revocart.payment.repository;
import com.revocart.payment.entity.ProcessedEvent; import org.springframework.data.jpa.repository.JpaRepository;
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent,Long> { boolean existsByEventIdAndConsumerGroup(String eventId,String consumerGroup); }
