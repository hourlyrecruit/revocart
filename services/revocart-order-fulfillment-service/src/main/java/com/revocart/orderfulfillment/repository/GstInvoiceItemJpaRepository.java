package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.GstInvoiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GstInvoiceItemJpaRepository extends JpaRepository<GstInvoiceItem, UUID> {
}
