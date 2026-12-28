package com.revocart.catalogsearch.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.exception.ErrorResponse;
import com.revocart.catalogsearch.service.CatalogService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "04 - Internal Catalog", description = "Manages internal catalog operations.")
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Catalog statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get catalog stats",
            description = """
                    PURPOSE:
                    Returns aggregate catalog statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts products and related catalog data.

                    WHEN TO USE:
                    Use from internal services that need catalog metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String providedToken) {
        verify(providedToken);
        return ResponseEntity.ok(catalogService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get product",
            description = """
                    PURPOSE:
                    Returns one product by ID for internal callers.

                    WHAT THIS API DOES:
                    Looks up the product and returns its details.

                    WHEN TO USE:
                    Use from internal services that need product data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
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