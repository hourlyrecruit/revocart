package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductMedia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductMediaJpaRepository extends JpaRepository<ProductMedia, UUID> {
}