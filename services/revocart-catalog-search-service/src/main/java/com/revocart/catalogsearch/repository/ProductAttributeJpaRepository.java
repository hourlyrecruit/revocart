package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductAttribute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductAttributeJpaRepository extends JpaRepository<ProductAttribute, UUID> {
}