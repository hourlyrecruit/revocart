package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryProductConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface InventoryProductConfigRepository extends JpaRepository<InventoryProductConfig, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO inventory_product_configs
                (catalog_product_id, inventory_model, low_stock_threshold, created_at, updated_at)
            VALUES (:productId, 'QUANTITY', 0, NOW(), NOW())
            ON CONFLICT (catalog_product_id) DO NOTHING
            """, nativeQuery = true)
    int insertQuantityIfAbsent(@Param("productId") UUID catalogProductId);
}
