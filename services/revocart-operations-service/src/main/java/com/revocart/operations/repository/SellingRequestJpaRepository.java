package com.revocart.operations.repository;

import com.revocart.operations.entity.SellingRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SellingRequestJpaRepository extends JpaRepository<SellingRequest, UUID> {
    List<SellingRequest> findByCustomerId(UUID customerId);
    List<SellingRequest> findByStatus(String status);
    List<SellingRequest> findByPreferredStoreId(UUID preferredStoreId);
}
