
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryMovement;
import com.revocart.inventoryrefurb.entity.StockMovementType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InventoryMovementRepository
        extends JpaRepository<InventoryMovement, Long> {

    List<InventoryMovement> findByInventoryBalance_IdOrderByCreatedAtDesc(
            Long inventoryBalanceId
    );

    List<InventoryMovement> findByMovementTypeOrderByCreatedAtDesc(
            StockMovementType movementType
    );

    List<InventoryMovement> findAllByOrderByCreatedAtDesc();

    List<InventoryMovement>
    findByInventoryBalance_IdAndMovementTypeOrderByCreatedAtDesc(
            Long inventoryBalanceId,
            StockMovementType movementType
    );

    List<InventoryMovement> findByReferenceIdOrderByCreatedAtDesc(
            String referenceId
    );
}
