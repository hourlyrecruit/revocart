package com.revocart.common.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository<T extends OutboxEvent> extends JpaRepository<T, UUID> {

    List<T> findByStatusOrderByCreatedAtAsc(OutboxStatus status,
                                            org.springframework.data.domain.Pageable pageable);

    @Query(value = "SELECT e.* FROM outbox_events e "
            + "WHERE e.status = :status "
            + "AND (e.next_retry_at IS NULL OR e.next_retry_at <= :now) "
            + "ORDER BY e.created_at ASC "
            + "LIMIT :limit "
            + "FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<T> findDueEventsForUpdate(@Param("status") String status,
                                  @Param("now") Instant now,
                                  @Param("limit") int limit);
}