package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.RegisterInventoryUnitRequest;
import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitStatusRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitResponse;
import com.revocart.inventoryrefurb.service.InventoryUnitService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/units")
@Tag(
        name = "Inventory Unit Management",
        description = "APIs for registering and managing individual inventory units using serial numbers and IMEI"
)
public class InventoryUnitController {

    private final InventoryUnitService inventoryUnitService;

    public InventoryUnitController(
            InventoryUnitService inventoryUnitService) {
        this.inventoryUnitService = inventoryUnitService;
    }

    @PostMapping
    @Operation(
            summary = "Register inventory unit",
            description = "Registers an individual inventory unit against an existing inventory balance using its serial number or IMEI."
    )
    public ResponseEntity<InventoryUnitResponse> registerUnit(
            @Valid @RequestBody RegisterInventoryUnitRequest request) {

        InventoryUnitResponse response =
                inventoryUnitService.registerUnit(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get inventory unit by ID",
            description = "Retrieves an individual inventory unit using its unique ID."
    )
    public ResponseEntity<InventoryUnitResponse> getUnitById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                inventoryUnitService.getUnitById(id)
        );
    }

    @GetMapping("/balance/{balanceId}")
    @Operation(
            summary = "Get units by inventory balance ID",
            description = "Retrieves all individual inventory units associated with a specific inventory balance."
    )
    public ResponseEntity<List<InventoryUnitResponse>>
    getUnitsByInventoryBalanceId(@PathVariable Long balanceId) {

        return ResponseEntity.ok(
                inventoryUnitService.getUnitsByInventoryBalanceId(balanceId)
        );
    }

    @GetMapping("/serial/{serialNumber}")
    @Operation(
            summary = "Find inventory unit by serial number",
            description = "Searches for an individual inventory unit using its unique serial number."
    )
    public ResponseEntity<InventoryUnitResponse> getUnitBySerialNumber(
            @PathVariable String serialNumber) {

        return ResponseEntity.ok(
                inventoryUnitService.getUnitBySerialNumber(serialNumber)
        );
    }

    @GetMapping("/imei/{imei}")
    @Operation(
            summary = "Find inventory unit by IMEI",
            description = "Searches for an individual inventory unit using its unique IMEI number."
    )
    public ResponseEntity<InventoryUnitResponse> getUnitByImei(
            @PathVariable String imei) {

        return ResponseEntity.ok(
                inventoryUnitService.getUnitByImei(imei)
        );
    }

    @PatchMapping("/{id}/status")
    @Operation(
            summary = "Update inventory unit status",
            description = "Updates the status of an individual inventory unit, such as AVAILABLE, RESERVED, SOLD, DAMAGED or QUARANTINED."
    )
    public ResponseEntity<InventoryUnitResponse> updateUnitStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateInventoryUnitStatusRequest request) {

        return ResponseEntity.ok(
                inventoryUnitService.updateUnitStatus(id, request)
        );
    }
}
