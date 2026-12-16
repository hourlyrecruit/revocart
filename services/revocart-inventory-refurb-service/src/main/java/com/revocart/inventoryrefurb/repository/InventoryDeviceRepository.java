package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryDevice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryDeviceRepository
        extends JpaRepository<InventoryDevice, UUID>, JpaSpecificationExecutor<InventoryDevice> {

    Optional<InventoryDevice> findBySellingRequestId(UUID sellingRequestId);

    boolean existsByImeiIgnoreCase(String imei);

    boolean existsBySerialNumberIgnoreCase(String serialNumber);

    long countByStatus(String status);

    long countBySourceType(String sourceType);

    long countBySourceTypeAndStatusNot(String sourceType, String status);

    long countByStatusIn(List<String> statuses);

    long countByCatalogProductId(UUID catalogProductId);

    long countByCatalogProductIdAndStatus(UUID catalogProductId, String status);

    long countByCatalogProductIdAndStatusNot(UUID catalogProductId, String status);

    long countByCatalogProductIdAndStatusIn(UUID catalogProductId, List<String> statuses);

    @Query("select count(d) from InventoryDevice d where d.catalogProductId = :productId and d.status = :status and d.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId)")
    long countByCatalogProductIdAndStatusForStore(@Param("productId") UUID catalogProductId,
                                                  @Param("status") String status,
                                                  @Param("storeId") UUID storeId);

    @Query("select count(d) from InventoryDevice d where d.catalogProductId = :productId and d.status <> :status and d.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId)")
    long countByCatalogProductIdAndStatusNotForStore(@Param("productId") UUID catalogProductId,
                                                     @Param("status") String status,
                                                     @Param("storeId") UUID storeId);

    @Query("select coalesce(sum(d.acquisitionCost), 0) from InventoryDevice d where d.status = :status")
    BigDecimal sumAcquisitionCostByStatus(@Param("status") String status);

    @Query("select coalesce(sum(d.acquisitionCost), 0) from InventoryDevice d where d.sourceType = :sourceType and d.status <> :excludedStatus")
    BigDecimal sumAcquisitionCostBySourceTypeAndStatusNot(@Param("sourceType") String sourceType,
                                                          @Param("excludedStatus") String excludedStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from InventoryDevice d where d.id = :id")
    Optional<InventoryDevice> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from InventoryDevice d where d.catalogProductId = :productId and d.status = 'AVAILABLE' order by d.createdAt asc, d.id asc")
    List<InventoryDevice> findAvailableForReservation(@Param("productId") UUID catalogProductId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from InventoryDevice d where d.catalogProductId = :productId and d.status = 'AVAILABLE' and d.warehouseId = :warehouseId order by d.createdAt asc, d.id asc")
    List<InventoryDevice> findAvailableForReservationByWarehouse(@Param("productId") UUID catalogProductId,
                                                                 @Param("warehouseId") UUID warehouseId,
                                                                 Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from InventoryDevice d where d.catalogProductId = :productId and d.status = 'AVAILABLE' and d.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId) order by d.createdAt asc, d.id asc")
    List<InventoryDevice> findAvailableForReservationByStore(@Param("productId") UUID catalogProductId,
                                                             @Param("storeId") UUID storeId,
                                                             Pageable pageable);

    @Query("select count(d) from InventoryDevice d where d.catalogProductId = :productId and d.warehouseId in (select w.id from Warehouse w where w.storeId = :storeId)")
    long countForStore(@Param("productId") UUID catalogProductId, @Param("storeId") UUID storeId);
}
