package com.revocart.catalogsearch.controller;
import io.swagger.v3.oas.annotations.Operation;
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
import com.revocart.catalogsearch.service.CatalogExtService;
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

@Tag(name = "03 - Catalog Ext", description = "Manages Catalog Ext operations for this service.")
@RestController
public class CatalogExtController {

    private final CatalogExtService service;

    public CatalogExtController(CatalogExtService service) {
        this.service = service;
    }

    // ---------------------------------------------------------------- Public

    @Operation(summary = "Search post")
    @PostMapping("/api/v1/search/products")
    public ResponseEntity<PageResponse<SearchProductResponse>> searchPost(
            @RequestBody SearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    @Operation(summary = "Search get")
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

    @Operation(summary = "Public variants")
    @GetMapping("/api/v1/products/{id}/variants")
    public ResponseEntity<List<VariantResponse>> publicVariants(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listVariants(id));
    }

    @Operation(summary = "Public media")
    @GetMapping("/api/v1/products/{id}/media")
    public ResponseEntity<List<ProductMediaResponse>> publicMedia(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listMedia(id));
    }

    @Operation(summary = "Homepage recommendations")
    @GetMapping("/api/v1/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> publicAttributes(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @Operation(summary = "Homepage recommendations")
    @GetMapping("/api/v1/recommendations/homepage")
    public ResponseEntity<List<SearchProductResponse>> homepageRecommendations(
            @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.homepageRecommendations(limit));
    }

    @Operation(summary = "Product recommendations")
    @GetMapping("/api/v1/recommendations/products/{id}")
    public ResponseEntity<List<SearchProductResponse>> productRecommendations(
            @PathVariable UUID id, @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.productRecommendations(id, limit));
    }

    @Operation(summary = "Cart recommendations")
    @GetMapping("/api/v1/recommendations/cart")
    public ResponseEntity<List<SearchProductResponse>> cartRecommendations(
            @RequestParam(required = false) List<UUID> productIds,
            @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(service.cartRecommendations(productIds, limit));
    }

    // ---------------------------------------------------------------- Admin

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List attributes")
    @GetMapping("/api/v1/admin/attributes")
    public ResponseEntity<List<AttributeResponse>> listAttributes() {
        return ResponseEntity.ok(service.listAttributes());
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create attribute")
    @PostMapping("/api/v1/admin/attributes")
    public ResponseEntity<AttributeResponse> createAttribute(
            @RequestBody AttributeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAttribute(request));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @PutMapping("/api/v1/admin/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> setAttributes(
            @PathVariable UUID id, @RequestBody Map<String, Object> values) {
        service.setProductAttributeValues(id, values);
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create variant")
    @GetMapping("/api/v1/admin/products/{id}/attributes")
    public ResponseEntity<Map<String, Object>> getAttributes(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProductAttributeValues(id));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create variant")
    @PostMapping("/api/v1/admin/products/{id}/variants")
    public ResponseEntity<VariantResponse> createVariant(
            @PathVariable UUID id, @RequestBody VariantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createVariant(id, request));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Admin variants")
    @GetMapping("/api/v1/admin/products/{id}/variants")
    public ResponseEntity<List<VariantResponse>> adminVariants(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listVariants(id));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Update variant")
    @PutMapping("/api/v1/admin/products/variants/{variantId}")
    public ResponseEntity<VariantResponse> updateVariant(
            @PathVariable UUID variantId, @RequestBody VariantRequest request) {
        return ResponseEntity.ok(service.updateVariant(variantId, request));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Add media")
    @PostMapping("/api/v1/admin/products/{id}/media")
    public ResponseEntity<ProductMediaResponse> addMedia(
            @PathVariable UUID id, @RequestBody ProductMediaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addMedia(id, request));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Admin media")
    @GetMapping("/api/v1/admin/products/{id}/media")
    public ResponseEntity<List<ProductMediaResponse>> adminMedia(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listMedia(id));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Set primary media")
    @PatchMapping("/api/v1/admin/products/{id}/media/{mediaId}/primary")
    public ResponseEntity<ProductMediaResponse> setPrimaryMedia(
            @PathVariable UUID id, @PathVariable UUID mediaId) {
        return ResponseEntity.ok(service.setPrimaryMedia(id, mediaId));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Delete media")
    @DeleteMapping("/api/v1/admin/products/{id}/media/{mediaId}")
    public ResponseEntity<Void> deleteMedia(@PathVariable UUID id, @PathVariable UUID mediaId) {
        service.deleteMedia(id, mediaId);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "List rules")
    @GetMapping("/api/v1/admin/recommendation-rules")
    public ResponseEntity<List<RecommendationRuleResponse>> listRules() {
        return ResponseEntity.ok(service.listRules());
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Create rule")
    @PostMapping("/api/v1/admin/recommendation-rules")
    public ResponseEntity<RecommendationRuleResponse> createRule(
            @RequestBody RecommendationRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRule(request));
    }

    @PreAuthorize("hasAnyAuthority('CATALOG_WRITE', 'CATALOG_PUBLISH', 'SEARCH_ADMIN')")
    @Operation(summary = "Set rule active")
    @PatchMapping("/api/v1/admin/recommendation-rules/{id}/active")
    public ResponseEntity<RecommendationRuleResponse> setRuleActive(
            @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setRuleActive(id, Boolean.TRUE.equals(body.get("active"))));
    }
}
