package com.revocart.catalogsearch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.dto.request.AttributeRequest;
import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.request.RecommendationRuleRequest;
import com.revocart.catalogsearch.dto.request.SearchRequest;
import com.revocart.catalogsearch.dto.request.VariantRequest;
import com.revocart.catalogsearch.dto.response.AttributeResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.dto.response.RecommendationRuleResponse;
import com.revocart.catalogsearch.dto.response.SearchProductResponse;
import com.revocart.catalogsearch.dto.response.VariantResponse;
import com.revocart.catalogsearch.exception.ErrorResponse;
import com.revocart.catalogsearch.service.CatalogExtService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "03 - Catalog Ext", description = "Manages extended catalog, search, variant, media, attribute, and recommendation operations.")
@RestController
public class CatalogExtController {

    private final CatalogExtService service;

    public CatalogExtController(CatalogExtService service) {
        this.service = service;
    }

    // ---------------------------------------------------------------- Public

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Search results returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class)))
    })
    @Operation(summary = "Search products",
            description = """
                    PURPOSE:
                    Searches products using a JSON request body.

                    WHAT THIS API DOES:
                    Applies query, category, brand, price, discount, and other filters, then returns a page of results.

                    WHEN TO USE:
                    Use for advanced product search from clients that send a structured request.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/api/v1/search/products")
    public ResponseEntity<PageResponse<SearchProductResponse>> searchPost(
            @RequestBody SearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Search results returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class)))
    })
    @Operation(summary = "Search products",
            description = """
                    PURPOSE:
                    Searches products using query parameters.

                    WHAT THIS API DOES:
                    Applies query, category, brand, price, discount, and other filters, then returns a page of results.

                    WHEN TO USE:
                    Use for simple product search from URLs or forms.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/search/products")
    public ResponseEntity<PageResponse<SearchProductResponse>> searchGet(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) BigDecimal priceMin,
            @RequestParam(required = false) BigDecimal priceMax,
            @RequestParam(required = false) BigDecimal discountMin,
            @RequestParam(required = false) BigDecimal discountMax,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) String variantSku,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(service.search(new SearchRequest(query, category, brand,
                model, productType, priceMin, priceMax, discountMin, discountMax, featured, variantSku,
                Map.of(), sort, page, size)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Variants returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = VariantResponse.class))))
    })
    @Operation(summary = "List public variants",
            description = """
                    PURPOSE:
                    Returns variants for a product.

                    WHAT THIS API DOES:
                    Lists public variants of the specified product.

                    WHEN TO USE:
                    Use when displaying product options.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/products/{id}/variants")
    public ResponseEntity<List<VariantResponse>> publicVariants(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listVariants(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ProductMediaResponse.class))))
    })
    @Operation(summary = "List public media",
            description = """
                    PURPOSE:
                    Returns media for a product.

                    WHAT THIS API DOES:
                    Lists public media of the specified product.

                    WHEN TO USE:
                    Use when displaying product images.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/products/{id}/media")
    public ResponseEntity<List<ProductMediaResponse>> publicMedia(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listMedia(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product attributes returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class)))
    })
    @Operation(summary = "Get product attributes",
            description = """
                    PURPOSE:
                    Returns attribute values for a product.

                    WHAT THIS API DOES:
                    Reads the attribute values of the specified product.

                    WHEN TO USE:
                    Use when displaying product specifications.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> publicAttributes(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Homepage recommendations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SearchProductResponse.class))))
    })
    @Operation(summary = "Homepage recommendations",
            description = """
                    PURPOSE:
                    Returns recommended products for the homepage.

                    WHAT THIS API DOES:
                    Selects products based on configured rules.

                    WHEN TO USE:
                    Use on the homepage.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/recommendations/homepage")
    public ResponseEntity<List<SearchProductResponse>> homepageRecommendations(
            @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.homepageRecommendations(limit));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product recommendations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SearchProductResponse.class))))
    })
    @Operation(summary = "Product recommendations",
            description = """
                    PURPOSE:
                    Returns recommended products for a product.

                    WHAT THIS API DOES:
                    Selects related products based on configured rules.

                    WHEN TO USE:
                    Use on a product detail page.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/recommendations/products/{id}")
    public ResponseEntity<List<SearchProductResponse>> productRecommendations(
            @PathVariable UUID id, @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.productRecommendations(id, limit));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart recommendations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SearchProductResponse.class))))
    })
    @Operation(summary = "Cart recommendations",
            description = """
                    PURPOSE:
                    Returns recommended products for a cart.

                    WHAT THIS API DOES:
                    Selects products based on the supplied product IDs.

                    WHEN TO USE:
                    Use in the cart.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/api/v1/recommendations/cart")
    public ResponseEntity<List<SearchProductResponse>> cartRecommendations(
            @RequestParam(required = false) List<UUID> productIds,
            @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.cartRecommendations(productIds, limit));
    }

    // ---------------------------------------------------------------- Admin

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Attributes returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = AttributeResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List attributes",
            description = """
                    PURPOSE:
                    Returns all catalog attributes.

                    WHAT THIS API DOES:
                    Lists attribute definitions.

                    WHEN TO USE:
                    Use when managing product attributes.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/api/v1/admin/attributes")
    public ResponseEntity<List<AttributeResponse>> listAttributes() {
        return ResponseEntity.ok(service.listAttributes());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Attribute created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = AttributeResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_DATA_TYPE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create attribute",
            description = """
                    PURPOSE:
                    Creates a catalog attribute.

                    WHAT THIS API DOES:
                    Validates and stores an attribute definition.

                    WHEN TO USE:
                    Use when adding a new product attribute.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PostMapping("/api/v1/admin/attributes")
    public ResponseEntity<AttributeResponse> createAttribute(
            @RequestBody AttributeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAttribute(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product attributes updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, ATTRIBUTE_NOT_FOUND or INVALID_ATTRIBUTE_VALUE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ATTRIBUTE_INACTIVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Set product attributes",
            description = """
                    PURPOSE:
                    Sets attribute values for a product.

                    WHAT THIS API DOES:
                    Validates and stores attribute values on the specified product.

                    WHEN TO USE:
                    Use when editing product specifications.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PutMapping("/api/v1/admin/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> setAttributes(
            @PathVariable UUID id, @RequestBody Map<String, Object> values) {
        service.setProductAttributeValues(id, values);
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product attributes returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Get product attributes",
            description = """
                    PURPOSE:
                    Returns attribute values for a product.

                    WHAT THIS API DOES:
                    Reads the attribute values of the specified product.

                    WHEN TO USE:
                    Use when viewing product specifications in admin.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/api/v1/admin/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> getAttributes(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Variant created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = VariantResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create variant",
            description = """
                    PURPOSE:
                    Creates a variant for a product.

                    WHAT THIS API DOES:
                    Validates and stores a product variant.

                    WHEN TO USE:
                    Use when adding a new product option.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PostMapping("/api/v1/admin/products/{id}/variants")
    public ResponseEntity<VariantResponse> createVariant(
            @PathVariable UUID id, @RequestBody VariantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createVariant(id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Variants returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = VariantResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List admin variants",
            description = """
                    PURPOSE:
                    Returns variants for a product in admin.

                    WHAT THIS API DOES:
                    Lists all variants of the specified product.

                    WHEN TO USE:
                    Use when managing product options.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/api/v1/admin/products/{id}/variants")
    public ResponseEntity<List<VariantResponse>> adminVariants(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listVariants(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Variant updated.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = VariantResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "VARIANT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Update variant",
            description = """
                    PURPOSE:
                    Updates a product variant.

                    WHAT THIS API DOES:
                    Validates and updates the specified variant.

                    WHEN TO USE:
                    Use when editing a product option.

                    IMPORTANT BUSINESS RULES:
                    - The variant must exist.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PutMapping("/api/v1/admin/products/variants/{variantId}")
    public ResponseEntity<VariantResponse> updateVariant(
            @PathVariable UUID variantId, @RequestBody VariantRequest request) {
        return ResponseEntity.ok(service.updateVariant(variantId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Media added.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ProductMediaResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_VARIANT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Add media",
            description = """
                    PURPOSE:
                    Adds media to a product.

                    WHAT THIS API DOES:
                    Validates and stores product media.

                    WHEN TO USE:
                    Use when uploading product images or media.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PostMapping("/api/v1/admin/products/{id}/media")
    public ResponseEntity<ProductMediaResponse> addMedia(
            @PathVariable UUID id, @RequestBody ProductMediaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addMedia(id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Media returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ProductMediaResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List admin media",
            description = """
                    PURPOSE:
                    Returns media for a product in admin.

                    WHAT THIS API DOES:
                    Lists all media of the specified product.

                    WHEN TO USE:
                    Use when managing product media.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/api/v1/admin/products/{id}/media")
    public ResponseEntity<List<ProductMediaResponse>> adminMedia(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listMedia(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Primary media set.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ProductMediaResponse.class)))),
            @ApiResponse(responseCode = "400", description = "INVALID_MEDIA.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Set primary media",
            description = """
                    PURPOSE:
                    Sets a product media item as primary.

                    WHAT THIS API DOES:
                    Marks the specified media as primary for the product.

                    WHEN TO USE:
                    Use when choosing the main product image.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PatchMapping("/api/v1/admin/products/{id}/media/{mediaId}/primary")
    public ResponseEntity<ProductMediaResponse> setPrimaryMedia(
            @PathVariable UUID id, @PathVariable UUID mediaId) {
        return ResponseEntity.ok(service.setPrimaryMedia(id, mediaId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Media deleted."),
            @ApiResponse(responseCode = "400", description = "INVALID_MEDIA.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "MEDIA_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Delete media",
            description = """
                    PURPOSE:
                    Deletes product media.

                    WHAT THIS API DOES:
                    Removes the specified media from the product.

                    WHEN TO USE:
                    Use when removing a product image.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @DeleteMapping("/api/v1/admin/products/{id}/media/{mediaId}")
    public ResponseEntity<Void> deleteMedia(@PathVariable UUID id, @PathVariable UUID mediaId) {
        service.deleteMedia(id, mediaId);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recommendation rules returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RecommendationRuleResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List recommendation rules",
            description = """
                    PURPOSE:
                    Returns recommendation rules.

                    WHAT THIS API DOES:
                    Lists configured recommendation rules.

                    WHEN TO USE:
                    Use when managing recommendations.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @GetMapping("/api/v1/admin/recommendation-rules")
    public ResponseEntity<List<RecommendationRuleResponse>> listRules() {
        return ResponseEntity.ok(service.listRules());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recommendation rule created.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RecommendationRuleResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_RULE_TYPE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create recommendation rule",
            description = """
                    PURPOSE:
                    Creates a recommendation rule.

                    WHAT THIS API DOES:
                    Validates and stores a recommendation rule.

                    WHEN TO USE:
                    Use when configuring recommendations.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PostMapping("/api/v1/admin/recommendation-rules")
    public ResponseEntity<RecommendationRuleResponse> createRule(
            @RequestBody RecommendationRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRule(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recommendation rule updated.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RecommendationRuleResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RULE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Set recommendation rule active",
            description = """
                    PURPOSE:
                    Activates or deactivates a recommendation rule.

                    WHAT THIS API DOES:
                    Updates the active flag of the specified rule.

                    WHEN TO USE:
                    Use when enabling or disabling a recommendation rule.

                    AUTHORIZATION:
                    Requires a valid bearer token with CATALOG_WRITE, CATALOG_PUBLISH or SEARCH_ADMIN.
                    """)
    @PatchMapping("/api/v1/admin/recommendation-rules/{id}/active")
    public ResponseEntity<RecommendationRuleResponse> setRuleActive(
            @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setRuleActive(id, Boolean.TRUE.equals(body.get("active"))));
    }
}