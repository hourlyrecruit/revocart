package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryStockTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryStockTransferRepository extends JpaRepository<InventoryStockTransfer, UUID> {

    Optional<InventoryStockTransfer> findByTransferReference(String transferReference);

    List<InventoryStockTransfer> findAllByOrderByCreatedAtDesc();
}
