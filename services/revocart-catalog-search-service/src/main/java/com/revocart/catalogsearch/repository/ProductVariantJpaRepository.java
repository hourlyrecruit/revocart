package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductVariantJpaRepository extends JpaRepository<ProductVariant, UUID> {
}