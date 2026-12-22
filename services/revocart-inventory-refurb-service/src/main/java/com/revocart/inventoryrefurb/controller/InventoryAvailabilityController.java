package com.revocart.inventoryrefurb.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.service.InventoryStockService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "03 - Inventory Availability", description = "Manages Inventory Availability operations for this service.")
@RestController
@RequestMapping("/api/v1/inventory/availability")
public class InventoryAvailabilityController {

    private final InventoryStockService inventoryStockService;

    public InventoryAvailabilityController(InventoryStockService inventoryStockService) {
        this.inventoryStockService = inventoryStockService;
    }

    @Operation(summary = "Availability")
    @GetMapping("/{catalogProductId}")
    public ResponseEntity<AvailabilityResponse> availability(
            @PathVariable UUID catalogProductId,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.availability(catalogProductId, storeId));
    }

    @Operation(summary = "Availability for")
    @GetMapping
    public ResponseEntity<List<AvailabilityResponse>> availabilityFor(
            @RequestParam List<UUID> productIds,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.availabilityFor(productIds, storeId));
    }
}
