
package com.revocart.catalogsearch.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ProductMediaResponse(

        UUID id,

        UUID productId,

        String storageKey,

        String mediaType,

        String fileName,

        String altText,

        Integer displayOrder,

        boolean primary,

        Instant createdAt,

        Instant updatedAt

) {
}
