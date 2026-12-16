package com.revocart.identity.repository;

import com.revocart.identity.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(com.revocart.identity.entity.OutboxStatus status,
                                                     org.springframework.data.domain.Pageable pageable);

    @Query("select e from OutboxEvent e where e.status = com.revocart.identity.entity.OutboxStatus.FAILED "
            + "and (:eventType is null or e.eventType = :eventType) "
            + "and (:topic is null or e.topic = :topic) "
            + "and (:aggregateId is null or e.aggregateId = :aggregateId) "
            + "and (:failedFrom is null or e.failedAt >= :failedFrom) "
            + "and (:failedTo is null or e.failedAt <= :failedTo)")
    Page<OutboxEvent> findFailedEvents(@Param("eventType") String eventType,
                                     @Param("topic") String topic,
                                     @Param("aggregateId") String aggregateId,
                                     @Param("failedFrom") Instant failedFrom,
                                     @Param("failedTo") Instant failedTo,
                                     Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from OutboxEvent e where e.id = :id")
    Optional<OutboxEvent> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT e.* FROM outbox_events e "
            + "WHERE e.status = :status "
            + "AND (e.next_retry_at IS NULL OR e.next_retry_at <= :now) "
            + "ORDER BY e.created_at ASC "
            + "LIMIT :limit "
            + "FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findDueEventsForUpdate(@Param("status") String status,
                                            @Param("now") Instant now,
                                            @Param("limit") int limit);
}
