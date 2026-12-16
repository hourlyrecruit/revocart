package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, UUID> {

    List<InventoryMovement> findByDeviceIdOrderByCreatedAtAscIdAsc(UUID deviceId);
}
