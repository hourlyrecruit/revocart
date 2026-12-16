
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.CreateProductRequest;
import com.revocart.catalogsearch.dto.request.UpdateProductRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.entity.ProductType;
import com.revocart.catalogsearch.entity.PublicationStatus;

import java.util.List;
import java.util.UUID;

public interface CatalogProductService {

    ProductDetailResponse createProduct(CreateProductRequest request);

    ProductDetailResponse getProductById(UUID productId);

    ProductDetailResponse getProductBySku(String sku);

    List<ProductDetailResponse> getProductsByPublicationStatus(
            PublicationStatus publicationStatus
    );

    List<ProductDetailResponse> getProductsByType(ProductType productType);

    ProductDetailResponse updateProduct(
            UUID productId,
            UpdateProductRequest request
    );

    ProductDetailResponse submitForModeration(UUID productId);

    ProductDetailResponse approveContent(UUID productId);

    ProductDetailResponse rejectContent(UUID productId);

    ProductDetailResponse publishProduct(UUID productId);

    ProductDetailResponse unpublishProduct(UUID productId);

    ProductDetailResponse archiveProduct(UUID productId);
}
