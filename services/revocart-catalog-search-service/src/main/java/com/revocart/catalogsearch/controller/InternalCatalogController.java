package com.revocart.catalogsearch.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.service.CatalogService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

@Tag(name = "04 - Internal Catalog", description = "Manages Internal Catalog operations for this service.")
@RestController
@RequestMapping("/internal/v1/catalog")
public class InternalCatalogController {

    private final CatalogService catalogService;
    private final String internalToken;

    public InternalCatalogController(CatalogService catalogService,
                                     @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.catalogService = catalogService;
        this.internalToken = internalToken;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String providedToken) {
        verify(providedToken);
        return ResponseEntity.ok(catalogService.stats());
    }

    @Operation(summary = "Get product")
    @GetMapping("/products/{id}")
    public ResponseEntity<ProductResponse> getProduct(
            @RequestHeader(value = "X-Internal-Token", required = false) String providedToken,
            @PathVariable UUID id) {
        verify(providedToken);
        return ResponseEntity.ok(catalogService.getInternal(id));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
