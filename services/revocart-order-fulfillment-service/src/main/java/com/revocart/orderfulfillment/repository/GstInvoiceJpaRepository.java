package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.GstInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GstInvoiceJpaRepository extends JpaRepository<GstInvoice, UUID> {
}
