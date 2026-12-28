package com.revocart.catalogsearch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.exception.ErrorResponse;
import com.revocart.catalogsearch.service.CatalogService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "02 - Catalog", description = "Manages public product catalog operations.")
@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Public product page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List products",
            description = """
                    PURPOSE:
                    Returns a page of public products.

                    WHAT THIS API DOES:
                    Filters products by query, category, brand, and product type, then returns a sorted page.

                    WHEN TO USE:
                    Use when a buyer browses the public catalog.

                    IMPORTANT BUSINESS RULES:
                    - Only public products are included.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "404", description = "PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get product",
            description = """
                    PURPOSE:
                    Returns one public product by ID.

                    WHAT THIS API DOES:
                    Looks up the product and returns its public details.

                    WHEN TO USE:
                    Use when a buyer opens a product page.

                    IMPORTANT BUSINESS RULES:
                    - The product must exist and be public.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/products/{id}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getPublic(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Category facets returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = FacetResponse.class))))
    })
    @Operation(summary = "Categories",
            description = """
                    PURPOSE:
                    Returns category facets for the public catalog.

                    WHAT THIS API DOES:
                    Lists available categories with counts.

                    WHEN TO USE:
                    Use to build category filters.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/categories")
    public ResponseEntity<List<FacetResponse>> categories() {
        return ResponseEntity.ok(catalogService.categories());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Brand facets returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = FacetResponse.class))))
    })
    @Operation(summary = "Brands",
            description = """
                    PURPOSE:
                    Returns brand facets for the public catalog.

                    WHAT THIS API DOES:
                    Lists available brands with counts.

                    WHEN TO USE:
                    Use to build brand filters.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/brands")
    public ResponseEntity<List<FacetResponse>> brands() {
        return ResponseEntity.ok(catalogService.brands());
    }
}