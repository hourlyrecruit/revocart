
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.RefurbishmentAttempt;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RefurbishmentAttemptRepository
        extends JpaRepository<RefurbishmentAttempt, Long> {

    // Get all attempts for a refurbishment job
    List<RefurbishmentAttempt>
    findByRefurbishmentJob_IdOrderByAttemptNumberAsc(Long jobId);

    // Get attempts by job and status
    List<RefurbishmentAttempt>
    findByRefurbishmentJob_IdAndStatus(
            Long jobId,
            RefurbishmentStatus status
    );

    // Get a specific attempt
    Optional<RefurbishmentAttempt>
    findByRefurbishmentJob_IdAndAttemptNumber(
            Long jobId,
            Integer attemptNumber
    );

    // Get the latest attempt
    Optional<RefurbishmentAttempt>
    findFirstByRefurbishmentJob_IdOrderByAttemptNumberDesc(Long jobId);

    // Get the next attempt number
    @Query("""
            SELECT COALESCE(MAX(a.attemptNumber), 0) + 1
            FROM RefurbishmentAttempt a
            WHERE a.refurbishmentJob.id = :jobId
            """)
    Integer findNextAttemptNumber(@Param("jobId") Long jobId);

    // Check whether an attempt already exists
    boolean existsByRefurbishmentJob_IdAndAttemptNumber(
            Long jobId,
            Integer attemptNumber
    );

    // Get all attempts by status
    List<RefurbishmentAttempt>
    findByStatusOrderByCreatedAtDesc(RefurbishmentStatus status);
    long countByRefurbishmentJob_Id(Long jobId);
    boolean existsByRefurbishmentJob_IdAndStatusIn(
            Long jobId,
            List<RefurbishmentStatus> statuses
    );
}
