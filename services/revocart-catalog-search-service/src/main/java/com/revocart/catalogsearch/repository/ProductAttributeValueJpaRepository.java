package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductAttributeValue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductAttributeValueJpaRepository extends JpaRepository<ProductAttributeValue, UUID> {
}