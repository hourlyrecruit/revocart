package com.revocart.catalogsearch.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.service.CatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "02 - Catalog", description = "Manages Catalog operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @Operation(summary = "List products")
    @GetMapping("/products")
    public ResponseEntity<PageResponse<ProductResponse>> listProducts(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String productType,
            @RequestParam(required = false, defaultValue = "featured") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(catalogService.listPublic(query, category, brand, productType, sort, page, size));
    }

    @Operation(summary = "Get product")
    @GetMapping("/products/{id}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getPublic(id));
    }

    @Operation(summary = "Categories")
    @GetMapping("/categories")
    public ResponseEntity<List<FacetResponse>> categories() {
        return ResponseEntity.ok(catalogService.categories());
    }

    @Operation(summary = "Brands")
    @GetMapping("/brands")
    public ResponseEntity<List<FacetResponse>> brands() {
        return ResponseEntity.ok(catalogService.brands());
    }
}
