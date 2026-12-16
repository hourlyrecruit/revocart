
package com.revocart.catalogsearch.dto.response;

import java.util.List;

public record ProductSearchResponse(

        List<ProductDetailResponse> products,

        long totalElements,

        int totalPages,

        int currentPage,

        int pageSize,

        boolean hasNext,

        boolean hasPrevious

) {
}
