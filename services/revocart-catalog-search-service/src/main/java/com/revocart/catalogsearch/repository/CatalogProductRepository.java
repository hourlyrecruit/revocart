package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.CatalogProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CatalogProductRepository extends JpaRepository<CatalogProduct, UUID> {
}