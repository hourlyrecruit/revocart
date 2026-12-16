
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductSearchRequest;
import com.revocart.catalogsearch.dto.response.ProductFacetResponse;
import com.revocart.catalogsearch.dto.response.ProductSearchResponse;

import java.util.List;

public interface ProductSearchService {

    ProductSearchResponse searchProducts(
            ProductSearchRequest request
    );

    List<String> getAutocompleteSuggestions(
            String query
    );

    ProductFacetResponse getProductFacets(
            ProductSearchRequest request
    );

    List<String> getPopularSearchSuggestions(
            String query
    );
}
