
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductSearchDocument;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

import java.util.List;
import java.util.UUID;

public interface ProductSearchRepository
        extends ElasticsearchRepository<ProductSearchDocument, UUID> {

    // Find products by category
    List<ProductSearchDocument> findByCategoryId(UUID categoryId);

    Page<ProductSearchDocument> findByCategoryId(
            UUID categoryId,
            Pageable pageable
    );

    // Find products by brand
    List<ProductSearchDocument> findByBrandId(UUID brandId);

    Page<ProductSearchDocument> findByBrandId(
            UUID brandId,
            Pageable pageable
    );

    // Find products by product type
    List<ProductSearchDocument> findByProductType(String productType);

    Page<ProductSearchDocument> findByProductType(
            String productType,
            Pageable pageable
    );

    // Find products by category and brand
    Page<ProductSearchDocument> findByCategoryIdAndBrandId(
            UUID categoryId,
            UUID brandId,
            Pageable pageable
    );

    // Find products by category, brand and product type
    Page<ProductSearchDocument> findByCategoryIdAndBrandIdAndProductType(
            UUID categoryId,
            UUID brandId,
            String productType,
            Pageable pageable
    );
}
