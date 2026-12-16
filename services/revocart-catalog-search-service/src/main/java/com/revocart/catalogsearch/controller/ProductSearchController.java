package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.ProductSearchRequest;
import com.revocart.catalogsearch.dto.response.ProductFacetResponse;
import com.revocart.catalogsearch.dto.response.ProductSearchResponse;
import com.revocart.catalogsearch.service.ProductSearchService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/catalog/search")
public class ProductSearchController {

    private final ProductSearchService productSearchService;

    public ProductSearchController(ProductSearchService productSearchService) {
        this.productSearchService = productSearchService;
    }

    // Search products with filters
    @PostMapping
    public ResponseEntity<ProductSearchResponse> searchProducts(
            @Valid @RequestBody ProductSearchRequest request) {

        return ResponseEntity.ok(
                productSearchService.searchProducts(request)
        );
    }

    // Get autocomplete suggestions
    @GetMapping("/autocomplete")
    public ResponseEntity<List<String>> getAutocompleteSuggestions(
            @RequestParam String query) {

        return ResponseEntity.ok(
                productSearchService.getAutocompleteSuggestions(query)
        );
    }

    // Get available product filter options
    @PostMapping("/facets")
    public ResponseEntity<ProductFacetResponse> getProductFacets(
            @RequestBody ProductSearchRequest request) {

        return ResponseEntity.ok(
                productSearchService.getProductFacets(request)
        );
    }

    // Get popular search suggestions
    @GetMapping("/popular")
    public ResponseEntity<List<String>> getPopularSearchSuggestions(
            @RequestParam(required = false, defaultValue = "") String query) {

        return ResponseEntity.ok(
                productSearchService.getPopularSearchSuggestions(query)
        );
    }
}
