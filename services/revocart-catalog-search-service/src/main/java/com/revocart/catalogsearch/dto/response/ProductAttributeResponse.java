
package com.revocart.catalogsearch.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ProductAttributeResponse(

        UUID id,

        UUID modelId,

        String name,

        String value,

        String unit,

        String attributeGroup,

        Instant createdAt,

        Instant updatedAt

) {
}
