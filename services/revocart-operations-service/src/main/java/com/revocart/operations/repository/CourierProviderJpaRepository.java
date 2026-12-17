package com.revocart.operations.repository;

import com.revocart.operations.entity.CourierProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CourierProviderJpaRepository extends JpaRepository<CourierProvider, UUID> {
    boolean existsByCode(String code);
    List<CourierProvider> findByActiveTrue();
}
