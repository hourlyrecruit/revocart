
package com.revocart.catalogsearch.dto.response;

import com.revocart.catalogsearch.entity.ProductType;
import com.revocart.catalogsearch.entity.PublicationStatus;

import java.time.Instant;
import java.util.UUID;

public record ProductDetailResponse(

        UUID id,

        UUID modelId,

        String sku,

        String title,

        ProductType productType,

        String refurbishmentGrade,

        PublicationStatus publicationStatus,

        String description,

        Instant createdAt,

        Instant updatedAt

) {
}
