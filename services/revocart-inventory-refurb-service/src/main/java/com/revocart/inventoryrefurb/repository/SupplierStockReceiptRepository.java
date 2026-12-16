package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.SupplierStockReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SupplierStockReceiptRepository extends JpaRepository<SupplierStockReceipt, UUID> {
}
