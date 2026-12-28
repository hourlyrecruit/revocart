package com.revocart.inventoryrefurb.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.exception.ErrorResponse;
import com.revocart.inventoryrefurb.service.InventoryStockService;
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

@Tag(name = "03 - Inventory Availability", description = "Manages public inventory availability lookups.")
@RestController
@RequestMapping("/api/v1/inventory/availability")
public class InventoryAvailabilityController {

    private final InventoryStockService inventoryStockService;

    public InventoryAvailabilityController(InventoryStockService inventoryStockService) {
        this.inventoryStockService = inventoryStockService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Availability returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AvailabilityResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or CATALOG_PRODUCT_REQUIRED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get availability",
            description = """
                    PURPOSE:
                    Returns stock availability for one catalog product.

                    WHAT THIS API DOES:
                    Calculates available, reserved, and total quantities, optionally for one store.

                    WHEN TO USE:
                    Use on product pages to show stock availability.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/{catalogProductId}")
    public ResponseEntity<AvailabilityResponse> availability(
            @PathVariable UUID catalogProductId,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.availability(catalogProductId, storeId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Availability list returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = AvailabilityResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or CATALOG_PRODUCT_REQUIRED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get availability for products",
            description = """
                    PURPOSE:
                    Returns stock availability for multiple catalog products.

                    WHAT THIS API DOES:
                    Calculates availability for each supplied product ID, optionally for one store.

                    WHEN TO USE:
                    Use on listing pages that show availability for many products.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping
    public ResponseEntity<List<AvailabilityResponse>> availabilityFor(
            @RequestParam List<UUID> productIds,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.availabilityFor(productIds, storeId));
    }
}