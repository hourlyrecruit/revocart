
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.RefurbishmentJob;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RefurbishmentJobRepository
        extends JpaRepository<RefurbishmentJob, Long> {

    @Query("""
    SELECT j
    FROM RefurbishmentJob j
    WHERE j.status IN (
        com.revocart.inventoryrefurb.entity.RefurbishmentStatus.PENDING,
        com.revocart.inventoryrefurb.entity.RefurbishmentStatus.IN_PROGRESS
    )
    ORDER BY j.createdAt ASC
    """)
    List<RefurbishmentJob> findActiveJobsForSlaMonitoring();

    // Existing inventory-unit refurbishment queries

    List<RefurbishmentJob> findByInventoryUnit_Id(Long inventoryUnitId);

    List<RefurbishmentJob> findByInventoryUnit_IdOrderByCreatedAtDesc(
            Long inventoryUnitId
    );

    boolean existsByInventoryUnit_IdAndStatusIn(
            Long inventoryUnitId,
            List<RefurbishmentStatus> statuses
    );

    // Used-device intake refurbishment queries

    Optional<RefurbishmentJob> findByUsedDeviceIntake_Id(
            Long intakeId
    );

    List<RefurbishmentJob> findByUsedDeviceIntake_IdOrderByCreatedAtDesc(
            Long intakeId
    );

    boolean existsByUsedDeviceIntake_Id(Long intakeId);

    // General refurbishment queries

    List<RefurbishmentJob> findByStatus(
            RefurbishmentStatus status
    );

    List<RefurbishmentJob> findByStatusOrderByCreatedAtDesc(
            RefurbishmentStatus status
    );

    List<RefurbishmentJob> findAllByOrderByCreatedAtDesc();

    // Lock refurbishment job during updates

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT job
        FROM RefurbishmentJob job
        WHERE job.id = :id
        """)
    Optional<RefurbishmentJob> findByIdForUpdate(
            @Param("id") Long id
    );
}
