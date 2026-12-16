package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryQualityCheck;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface InventoryQualityCheckRepository extends JpaRepository<InventoryQualityCheck, UUID> {

    List<InventoryQualityCheck> findByDeviceIdOrderByCheckedAtAscIdAsc(UUID deviceId);

    @Query(value = """
            SELECT DISTINCT ON (check_type) result
            FROM inventory_quality_checks
            WHERE device_id = :deviceId
            ORDER BY check_type, checked_at DESC, id DESC
            """, nativeQuery = true)
    List<String> findLatestResultsByCheckType(@Param("deviceId") UUID deviceId);
}
