
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductModerationRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.dto.response.ProductModerationResponse;

import java.util.List;
import java.util.UUID;

public interface ProductModerationService {

    ProductDetailResponse submitForModeration(UUID productId);

    List<ProductDetailResponse> getPendingModerationProducts();

    ProductDetailResponse approveProduct(
            UUID productId,
            ProductModerationRequest request
    );

    ProductDetailResponse rejectProduct(
            UUID productId,
            ProductModerationRequest request
    );

    ProductDetailResponse getModerationStatus(UUID productId);

    List<ProductModerationResponse> getModerationHistory(UUID productId);
}
