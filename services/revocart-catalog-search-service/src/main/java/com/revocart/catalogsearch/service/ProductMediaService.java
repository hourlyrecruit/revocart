
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;

import java.util.List;
import java.util.UUID;

public interface ProductMediaService {

    // Add media metadata to a product
    ProductMediaResponse addProductMedia(
            UUID productId,
            ProductMediaRequest request
    );

    // Retrieve media by ID
    ProductMediaResponse getMediaById(UUID mediaId);

    // Retrieve all media associated with a product
    List<ProductMediaResponse> getMediaByProductId(
            UUID productId
    );

    // Update existing media metadata
    ProductMediaResponse updateProductMedia(
            UUID mediaId,
            ProductMediaRequest request
    );

    // Set a product image as the primary image
    ProductMediaResponse setPrimaryMedia(UUID mediaId);

    // Delete product media metadata
    void deleteProductMedia(UUID mediaId);

    // Reorder product media
    List<ProductMediaResponse> reorderProductMedia(
            UUID productId,
            List<UUID> mediaIds
    );
}
