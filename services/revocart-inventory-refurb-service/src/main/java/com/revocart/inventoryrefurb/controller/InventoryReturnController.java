package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.ProcessReturnRequest;
import com.revocart.inventoryrefurb.dto.request.ReturnInspectionRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReturnResponse;
import com.revocart.inventoryrefurb.entity.ReturnInspectionStatus;
import com.revocart.inventoryrefurb.service.InventoryReturnService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/returns")
@Tag(
        name = "Inventory Return Management",
        description = "APIs for receiving returned products and managing quality inspections"
)
public class InventoryReturnController {

    private final InventoryReturnService inventoryReturnService;

    public InventoryReturnController(
            InventoryReturnService inventoryReturnService) {

        this.inventoryReturnService = inventoryReturnService;
    }

    // Receive a returned product
    @PostMapping
    @Operation(
            summary = "Receive returned product",
            description = "Registers a sold inventory unit returned by a customer for inspection"
    )
    public ResponseEntity<InventoryReturnResponse> receiveReturn(
            @Valid @RequestBody ProcessReturnRequest request) {

        InventoryReturnResponse response =
                inventoryReturnService.receiveReturn(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // Get return details
    @GetMapping("/{returnId}")
    @Operation(
            summary = "Get return by ID",
            description = "Retrieves return and inspection details"
    )
    public ResponseEntity<InventoryReturnResponse> getReturnById(
            @PathVariable Long returnId) {

        return ResponseEntity.ok(
                inventoryReturnService.getReturnById(returnId)
        );
    }

    // Get return history for an inventory unit
    @GetMapping("/unit/{inventoryUnitId}")
    @Operation(
            summary = "Get returns by inventory unit",
            description = "Retrieves the return history of an inventory unit"
    )
    public ResponseEntity<List<InventoryReturnResponse>>
    getReturnsByInventoryUnit(
            @PathVariable Long inventoryUnitId) {

        return ResponseEntity.ok(
                inventoryReturnService.getReturnsByInventoryUnit(
                        inventoryUnitId
                )
        );
    }

    // Get returns by inspection status
    @GetMapping("/status/{status}")
    @Operation(
            summary = "Get returns by inspection status",
            description = "Retrieves returns filtered by inspection status"
    )
    public ResponseEntity<List<InventoryReturnResponse>>
    getReturnsByStatus(
            @PathVariable ReturnInspectionStatus status) {

        return ResponseEntity.ok(
                inventoryReturnService.getReturnsByStatus(status)
        );
    }

    // Inspect a returned product
    @PatchMapping("/{returnId}/inspect")
    @Operation(
            summary = "Inspect returned product",
            description = "Approves or rejects a returned product after quality inspection"
    )
    public ResponseEntity<InventoryReturnResponse> inspectReturn(
            @PathVariable Long returnId,
            @Valid @RequestBody ReturnInspectionRequest request) {

        return ResponseEntity.ok(
                inventoryReturnService.inspectReturn(
                        returnId,
                        request
                )
        );
    }
}