
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.InventoryReconciliationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReconciliationResponse;
import com.revocart.inventoryrefurb.service.InventoryReconciliationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/reconciliations")
@Tag(
        name = "Inventory Reconciliation",
        description = "APIs for physical inventory reconciliation and history"
)
public class InventoryReconciliationController {

    private final InventoryReconciliationService reconciliationService;

    public InventoryReconciliationController(
            InventoryReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @PostMapping
    @Operation(
            summary = "Reconcile inventory",
            description = "Compares physical stock with system stock, "
                    + "updates inventory and records the discrepancy"
    )
    public ResponseEntity<InventoryReconciliationResponse> reconcileInventory(
            @Valid @RequestBody InventoryReconciliationRequest request) {

        InventoryReconciliationResponse response =
                reconciliationService.reconcileInventory(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get reconciliation by ID")
    public ResponseEntity<InventoryReconciliationResponse> getById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reconciliationService.getReconciliationById(id)
        );
    }

    @GetMapping("/balance/{inventoryBalanceId}")
    @Operation(summary = "Get reconciliation history by inventory balance")
    public ResponseEntity<List<InventoryReconciliationResponse>>
    getHistoryByBalance(@PathVariable Long inventoryBalanceId) {

        return ResponseEntity.ok(
                reconciliationService.getReconciliationHistory(
                        inventoryBalanceId
                )
        );
    }

    @GetMapping
    @Operation(summary = "Get all reconciliation records")
    public ResponseEntity<List<InventoryReconciliationResponse>>
    getAllReconciliations() {

        return ResponseEntity.ok(
                reconciliationService.getAllReconciliations()
        );
    }
}
