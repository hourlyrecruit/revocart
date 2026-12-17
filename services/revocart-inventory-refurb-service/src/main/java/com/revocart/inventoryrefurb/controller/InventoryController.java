package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.AddInventoryRequest;
import com.revocart.inventoryrefurb.dto.request.AdjustInventoryRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryBalanceResponse;
import com.revocart.inventoryrefurb.service.InventoryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
@Tag(
        name = "Inventory Management",
        description = "APIs for managing product inventory, stock quantities, and location-wise stock"
)
@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    // Add stock
    @Operation(
            summary = "Add stock",
            description = "Adds stock for a product at a specific location and product condition. "
                    + "Creates a new inventory balance if one does not already exist."
    )
    @PostMapping
    public ResponseEntity<InventoryBalanceResponse> addStock(
            @Valid @RequestBody AddInventoryRequest request) {

        InventoryBalanceResponse response =
                inventoryService.addStock(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // Get inventory by ID
    @Operation(
            summary = "Get inventory by ID",
            description = "Retrieves inventory balance details using the inventory balance ID."
    )
    @GetMapping("/{id}")
    public ResponseEntity<InventoryBalanceResponse> getInventoryById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                inventoryService.getInventoryById(id)
        );
    }

    // Get inventory by product ID
    @Operation(
            summary = "Get inventory by product ID",
            description = "Retrieves all inventory balances associated with the specified product ID."
    )
    @GetMapping("/product/{productId}")
    public ResponseEntity<List<InventoryBalanceResponse>>
    getInventoryByProductId(@PathVariable Long productId) {

        return ResponseEntity.ok(
                inventoryService.getInventoryByProductId(productId)
        );
    }

    // Get inventory by SKU
    @Operation(
            summary = "Get inventory by SKU",
            description = "Retrieves inventory balances for the specified product SKU across locations."
    )
    @GetMapping("/sku/{sku}")
    public ResponseEntity<List<InventoryBalanceResponse>>
    getInventoryBySku(@PathVariable String sku) {

        return ResponseEntity.ok(
                inventoryService.getInventoryBySku(sku)
        );
    }

    // Get inventory by location ID
    @Operation(
            summary = "Get inventory by location ID",
            description = "Retrieves all inventory balances available at the specified location."
    )
    @GetMapping("/location/{locationId}")
    public ResponseEntity<List<InventoryBalanceResponse>>
    getInventoryByLocationId(@PathVariable Long locationId) {

        return ResponseEntity.ok(
                inventoryService.getInventoryByLocationId(locationId)
        );
    }

    // Adjust stock quantity
    @Operation(
            summary = "Adjust stock quantity",
            description = "Increases or decreases the on-hand stock quantity. "
                    + "Prevents adjustments that would reduce stock below the reserved quantity."
    )
    @PatchMapping("/{id}/adjust")
    public ResponseEntity<InventoryBalanceResponse> adjustStock(
            @PathVariable Long id,
            @Valid @RequestBody AdjustInventoryRequest request) {

        return ResponseEntity.ok(
                inventoryService.adjustStock(id, request)
        );
    }
}
