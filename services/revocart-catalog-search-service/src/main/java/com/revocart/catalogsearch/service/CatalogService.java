package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductRequest;
import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CatalogService {
    PageResponse<ProductResponse> listPublic(String query, String category, String brand,
                                            String productType, String sort, int page, int size);

    PageResponse<ProductResponse> listAdmin(String query, String category, String brand,
                                           String productType, String status, String sort, int page, int size);

    ProductResponse getPublic(UUID id);

    ProductResponse getInternal(UUID id);

    List<FacetResponse> categories();

    List<FacetResponse> brands();

    ProductResponse create(ProductRequest request);

    ProductResponse update(UUID id, ProductRequest request);

    Map<String, Object> stats();
}
