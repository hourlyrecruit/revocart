package com.revocart.reporting.repository;

import com.revocart.reporting.entity.GeneratedReportJob;
import com.revocart.reporting.entity.ReportJobStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeneratedReportJobRepository extends JpaRepository<GeneratedReportJob, UUID> {

    /** Idempotent POST: a retry with the same key by the same admin returns the original job. */
    Optional<GeneratedReportJob> findByRequestedByAdminIdAndIdempotencyKey(UUID requestedByAdminId,
                                                                           String idempotencyKey);

    /** Worker polling: oldest first. */
    List<GeneratedReportJob> findByStatusOrderByRequestedAtAsc(ReportJobStatus status, Pageable pageable);

    /**
     * Atomically claims a job for generation. The status guard in the WHERE clause means that
     * if two workers race, exactly one gets 1 back and the other gets 0.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update GeneratedReportJob j
               set j.status = com.revocart.reporting.entity.ReportJobStatus.GENERATING,
                   j.startedAt = :now
             where j.id = :id
               and j.status = com.revocart.reporting.entity.ReportJobStatus.REQUESTED
            """)
    int claim(@Param("id") UUID id, @Param("now") Instant now);

    /** Retention sweep: COMPLETED files past their expiry become EXPIRED. Returns rows changed. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update GeneratedReportJob j
               set j.status = com.revocart.reporting.entity.ReportJobStatus.EXPIRED
             where j.status = com.revocart.reporting.entity.ReportJobStatus.COMPLETED
               and j.expiresAt < :now
            """)
    int expireCompleted(@Param("now") Instant now);
}