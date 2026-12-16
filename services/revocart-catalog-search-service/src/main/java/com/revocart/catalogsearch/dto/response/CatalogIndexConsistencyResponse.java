
package com.revocart.catalogsearch.dto.response;

import java.util.List;
import java.util.UUID;

public record CatalogIndexConsistencyResponse(

        long totalPublishedProducts,

        long totalIndexedProducts,

        List<UUID> missingProductIds,

        List<UUID> staleProductIds,

        List<UUID> outdatedProductIds,

        boolean consistent

) {
}
