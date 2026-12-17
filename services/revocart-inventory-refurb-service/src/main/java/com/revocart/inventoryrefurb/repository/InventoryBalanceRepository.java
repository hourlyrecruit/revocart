
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.ProductCondition;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryBalanceRepository
        extends JpaRepository<InventoryBalance, Long> {

    @Query("""
    SELECT b
    FROM InventoryBalance b
    WHERE (:productId IS NULL OR b.productId = :productId)
      AND (:sku IS NULL OR LOWER(b.sku) LIKE LOWER(CONCAT('%', :sku, '%')))
      AND (:locationId IS NULL OR b.locationId = :locationId)
      AND (:productCondition IS NULL OR b.productCondition = :productCondition)
    """)
    Page<InventoryBalance> searchInventory(
            @Param("productId") Long productId,
            @Param("sku") String sku,
            @Param("locationId") Long locationId,
            @Param("productCondition") ProductCondition productCondition,
            Pageable pageable
    );

    @Query("""
    SELECT b
    FROM InventoryBalance b
    WHERE (b.quantityOnHand - b.quantityReserved) <= :threshold
    ORDER BY (b.quantityOnHand - b.quantityReserved) ASC
    """)
    List<InventoryBalance> findLowStockBalances(
            @Param("threshold") Integer threshold
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT ib FROM InventoryBalance ib
    WHERE ib.id IN :ids
    ORDER BY ib.id
    """)
    List<InventoryBalance> findAllByIdsForUpdate(
            @Param("ids") List<Long> ids
    );
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ib
        FROM InventoryBalance ib
        WHERE ib.productId = :productId
          AND ib.locationId = :locationId
          AND ib.productCondition = :productCondition
        """)
    Optional<InventoryBalance> findByProductLocationAndConditionForUpdate(
            @Param("productId") Long productId,
            @Param("locationId") Long locationId,
            @Param("productCondition") ProductCondition productCondition
    );

    Optional<InventoryBalance> findByProductIdAndLocationIdAndProductCondition(
            Long productId,
            Long locationId,
            ProductCondition productCondition
    );

    List<InventoryBalance> findByProductId(Long productId);

    List<InventoryBalance> findByLocationId(Long locationId);

    List<InventoryBalance> findBySku(String sku);

    List<InventoryBalance> findByProductCondition(
            ProductCondition productCondition
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ib
            FROM InventoryBalance ib
            WHERE ib.id = :id
            """)
    Optional<InventoryBalance> findByIdForUpdate(
            @Param("id") Long id
    );

    boolean existsByProductIdAndLocationIdAndProductCondition(
            Long productId,
            Long locationId,
            ProductCondition productCondition
    );
}
