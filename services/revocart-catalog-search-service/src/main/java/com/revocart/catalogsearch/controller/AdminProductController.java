package com.revocart.catalogsearch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.dto.request.ProductRequest;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.exception.ErrorResponse;
import com.revocart.catalogsearch.service.CatalogService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@Tag(name = "01 - Admin Product", description = "Manages product administration operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/products")
@PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
public class AdminProductController {

    private final CatalogService catalogService;

    public AdminProductController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin product page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List products",
            description = """
                    PURPOSE:
                    Returns a page of products for administration.

                    WHAT THIS API DOES:
                    Filters products by query, category, brand, product type, and status, then returns a sorted page.

                    WHEN TO USE:
                    Use when an authorized catalog administrator needs to browse or search products.

                    IMPORTANT BUSINESS RULES:
                    - Admin-only product data may include non-public statuses.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping
    public ResponseEntity<PageResponse<ProductResponse>> listProducts(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(catalogService.listAdmin(query, category, brand, productType, status, sort, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Catalog statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get catalog stats",
            description = """
                    PURPOSE:
                    Returns aggregate catalog statistics.

                    WHAT THIS API DOES:
                    Counts products and related catalog data for administration.

                    WHEN TO USE:
                    Use on admin dashboards.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        return ResponseEntity.ok(catalogService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Product created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_PRODUCT_TYPE or INVALID_PRICE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create product",
            description = """
                    PURPOSE:
                    Creates a new catalog product.

                    WHAT THIS API DOES:
                    Validates the product request and stores the product.

                    WHEN TO USE:
                    Use when an authorized administrator adds a product.

                    IMPORTANT BUSINESS RULES:
                    - Product type and price are validated.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.create(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_PRODUCT_TYPE or INVALID_PRICE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update product",
            description = """
                    PURPOSE:
                    Updates an existing catalog product.

                    WHAT THIS API DOES:
                    Validates the product request and updates the stored product.

                    WHEN TO USE:
                    Use when an authorized administrator edits a product.

                    IMPORTANT BUSINESS RULES:
                    - The product must exist.
                    - Product type and price are validated.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> update(@PathVariable UUID id,
                                                 @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.ok(catalogService.update(id, request));
    }
}