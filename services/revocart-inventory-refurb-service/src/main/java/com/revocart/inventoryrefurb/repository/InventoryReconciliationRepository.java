
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryReconciliation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryReconciliationRepository
        extends JpaRepository<InventoryReconciliation, Long> {

    // Find reconciliation records by inventory balance
    List<InventoryReconciliation>
    findByInventoryBalance_IdOrderByReconciledAtDesc(Long inventoryBalanceId);

    // Retrieve all reconciliation records, newest first
    List<InventoryReconciliation>
    findAllByOrderByReconciledAtDesc();

    // Find reconciliation records by SKU
    List<InventoryReconciliation>
    findByInventoryBalance_SkuOrderByReconciledAtDesc(String sku);

}
