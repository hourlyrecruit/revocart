
package com.revocart.catalogsearch.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ProductModelResponse(

        UUID id,

        UUID brandId,

        String brandName,

        UUID categoryId,

        String categoryName,

        String name,

        String modelNumber,

        String description,

        boolean active,

        Instant createdAt,

        Instant updatedAt

) {
}
