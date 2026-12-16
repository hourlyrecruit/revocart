package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryStockItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryStockItemRepository
        extends JpaRepository<InventoryStockItem, UUID>, JpaSpecificationExecutor<InventoryStockItem> {

    Optional<InventoryStockItem> findByCatalogProductIdAndVariantKeyAndWarehouseId(
            UUID catalogProductId, String variantKey, UUID warehouseId);

    long countByCatalogProductId(UUID catalogProductId);

    List<InventoryStockItem> findByCatalogProductId(UUID catalogProductId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStockItem s where s.id = :id")
    Optional<InventoryStockItem> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStockItem s where s.catalogProductId = :productId and s.variantKey = :variantKey and s.warehouseId = :warehouseId")
    Optional<InventoryStockItem> findByProductVariantWarehouseForUpdate(@Param("productId") UUID catalogProductId,
                                                                       @Param("variantKey") String variantKey,
                                                                       @Param("warehouseId") UUID warehouseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStockItem s where s.catalogProductId = :productId and s.variantKey = :variantKey and s.onHandQuantity - s.reservedQuantity > 0 order by s.warehouseId asc")
    List<InventoryStockItem> lockAvailableStockRows(@Param("productId") UUID catalogProductId,
                                                    @Param("variantKey") String variantKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStockItem s where s.catalogProductId = :productId and s.variantKey = :variantKey and s.warehouseId = :warehouseId and s.onHandQuantity - s.reservedQuantity > 0 order by s.warehouseId asc")
    List<InventoryStockItem> lockAvailableStockRowsByWarehouse(@Param("productId") UUID catalogProductId,
                                                               @Param("variantKey") String variantKey,
                                                               @Param("warehouseId") UUID warehouseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStockItem s where s.catalogProductId = :productId and s.variantKey = :variantKey and s.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId) and s.onHandQuantity - s.reservedQuantity > 0 order by s.warehouseId asc")
    List<InventoryStockItem> lockAvailableStockRowsByStore(@Param("productId") UUID catalogProductId,
                                                           @Param("variantKey") String variantKey,
                                                           @Param("storeId") UUID storeId);

    @Query("select s from InventoryStockItem s where s.catalogProductId = :productId and s.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId)")
    List<InventoryStockItem> findByProductAndStore(@Param("productId") UUID catalogProductId,
                                                   @Param("storeId") UUID storeId);

    @Query("select coalesce(sum(s.onHandQuantity), 0) from InventoryStockItem s")
    long sumOnHandQuantity();

    @Query("select coalesce(sum(s.reservedQuantity), 0) from InventoryStockItem s")
    long sumReservedQuantity();

    @Modifying
    @Query(value = """
            INSERT INTO inventory_stock_items
                (id, catalog_product_id, variant_key, warehouse_id, sku, on_hand_quantity,
                 reserved_quantity, low_stock_threshold, last_unit_cost, currency, version,
                 created_at, updated_at)
            VALUES (:id, :productId, :variantKey, :warehouseId, :sku, :quantity, 0, 0, :unitCost,
                    :currency, 0, NOW(), NOW())
            ON CONFLICT (catalog_product_id, variant_key, warehouse_id)
            DO UPDATE SET on_hand_quantity = inventory_stock_items.on_hand_quantity
                               + EXCLUDED.on_hand_quantity,
                          last_unit_cost = EXCLUDED.last_unit_cost,
                          sku = COALESCE(EXCLUDED.sku, inventory_stock_items.sku),
                          version = inventory_stock_items.version + 1,
                          updated_at = NOW()
            """, nativeQuery = true)
    int upsertQuantityReceipt(@Param("id") UUID id,
                              @Param("productId") UUID catalogProductId,
                              @Param("variantKey") String variantKey,
                              @Param("warehouseId") UUID warehouseId,
                              @Param("sku") String sku,
                              @Param("quantity") int quantity,
                              @Param("unitCost") java.math.BigDecimal unitCost,
                              @Param("currency") String currency);

    @Modifying
    @Query(value = """
            INSERT INTO inventory_stock_items
                (id, catalog_product_id, variant_key, warehouse_id, sku, on_hand_quantity,
                 reserved_quantity, low_stock_threshold, currency, version, created_at, updated_at)
            VALUES (:id, :productId, :variantKey, :warehouseId, :sku, 0, 0, 0, :currency, 0, NOW(), NOW())
            ON CONFLICT (catalog_product_id, variant_key, warehouse_id) DO NOTHING
            """, nativeQuery = true)
    int insertStockItemIfAbsent(@Param("id") UUID id,
                                @Param("productId") UUID catalogProductId,
                                @Param("variantKey") String variantKey,
                                @Param("warehouseId") UUID warehouseId,
                                @Param("sku") String sku,
                                @Param("currency") String currency);
}
