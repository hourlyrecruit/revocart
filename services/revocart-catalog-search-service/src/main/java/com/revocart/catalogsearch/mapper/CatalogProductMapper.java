
package com.revocart.catalogsearch.mapper;

import com.revocart.catalogsearch.dto.request.CreateProductRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.entity.CatalogProduct;

import org.springframework.stereotype.Component;

@Component
public class CatalogProductMapper {

    // Convert create request into product entity
    public CatalogProduct toEntity(CreateProductRequest request) {

        return new CatalogProduct(
                request.modelId(),
                request.sku().trim(),
                request.title().trim(),
                request.productType(),
                normalize(request.refurbishmentGrade()),
                normalize(request.description())
        );
    }

    // Convert product entity into response DTO
    public ProductDetailResponse toResponse(CatalogProduct product) {

        return new ProductDetailResponse(
                product.getId(),
                product.getModelId(),
                product.getSku(),
                product.getTitle(),
                product.getProductType(),
                product.getRefurbishmentGrade(),
                product.getPublicationStatus(),
                product.getDescription(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    // Normalize optional string fields
    private String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}
