
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.entity.PublicationStatus;
import com.revocart.catalogsearch.entity.ProductType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogProductRepository
        extends JpaRepository<CatalogProduct, UUID> {

    Optional<CatalogProduct> findBySku(String sku);

    boolean existsBySku(String sku);

    // Find products by publication status
    List<CatalogProduct> findByPublicationStatus(
            PublicationStatus publicationStatus
    );

    // Find products by publication status with pagination
    Page<CatalogProduct> findByPublicationStatus(
            PublicationStatus publicationStatus,
            Pageable pageable
    );

    // Find products by product type
    List<CatalogProduct> findByProductType(
            ProductType productType
    );
}
