
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryUnit;
import com.revocart.inventoryrefurb.entity.StockUnitStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryUnitRepository
        extends JpaRepository<InventoryUnit, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT u
    FROM InventoryUnit u
    WHERE u.id = :id
    """)
    Optional<InventoryUnit> findByIdForUpdate(@Param("id") Long id);

    List<InventoryUnit> findByInventoryBalance_Id(Long inventoryBalanceId);

    List<InventoryUnit> findByInventoryBalance_IdAndStatus(
            Long inventoryBalanceId,
            StockUnitStatus status
    );

    Optional<InventoryUnit> findBySerialNumber(String serialNumber);

    Optional<InventoryUnit> findByImei(String imei);

    List<InventoryUnit> findByStatus(StockUnitStatus status);

    boolean existsBySerialNumber(String serialNumber);

    boolean existsByImei(String imei);

    long countByInventoryBalance_IdAndStatus(
            Long inventoryBalanceId,
            StockUnitStatus status
    );
}
