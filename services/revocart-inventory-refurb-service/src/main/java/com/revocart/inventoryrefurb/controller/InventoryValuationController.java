package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.UpdateInventoryUnitCostRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryUnitCostResponse;
import com.revocart.inventoryrefurb.dto.response.InventoryValuationResponse;
import com.revocart.inventoryrefurb.service.InventoryValuationService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/valuation")
public class InventoryValuationController {

    private final InventoryValuationService inventoryValuationService;

    public InventoryValuationController(
            InventoryValuationService inventoryValuationService) {
        this.inventoryValuationService = inventoryValuationService;
    }

    @PatchMapping("/balances/{balanceId}/unit-cost")
    public ResponseEntity<InventoryUnitCostResponse> updateUnitCost(
            @PathVariable Long balanceId,
            @Valid @RequestBody UpdateInventoryUnitCostRequest request) {

        return ResponseEntity.ok(
                inventoryValuationService.updateUnitCost(balanceId, request));
    }

    @GetMapping("/summary")
    public ResponseEntity<InventoryValuationResponse> getInventoryValuation() {

        return ResponseEntity.ok(
                inventoryValuationService.getInventoryValuation());
    }
}