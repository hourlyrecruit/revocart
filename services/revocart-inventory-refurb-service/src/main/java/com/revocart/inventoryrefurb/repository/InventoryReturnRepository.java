
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryReturn;
import com.revocart.inventoryrefurb.entity.ReturnInspectionStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryReturnRepository
        extends JpaRepository<InventoryReturn, Long> {

    List<InventoryReturn> findByInventoryUnit_Id(
            Long inventoryUnitId
    );

    List<InventoryReturn> findByInspectionStatus(
            ReturnInspectionStatus inspectionStatus
    );

    List<InventoryReturn> findByInventoryUnit_IdOrderByReceivedAtDesc(
            Long inventoryUnitId
    );

    boolean existsByInventoryUnit_Id(
            Long inventoryUnitId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM InventoryReturn r
            WHERE r.id = :id
            """)
    Optional<InventoryReturn> findByIdForUpdate(
            @Param("id") Long id
    );
}
