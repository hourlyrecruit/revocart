
package com.revocart.catalogsearch.dto.response;

import java.util.List;
import java.util.UUID;

public record ProductFacetResponse(

        List<CategoryFacet> categories,

        List<BrandFacet> brands,

        List<ProductTypeFacet> productTypes

) {

    public record CategoryFacet(
            UUID categoryId,
            String categoryName,
            long productCount
    ) {
    }

    public record BrandFacet(
            UUID brandId,
            String brandName,
            long productCount
    ) {
    }

    public record ProductTypeFacet(
            String productType,
            long productCount
    ) {
    }
}
