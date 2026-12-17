
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.StockAuditResponse;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.service.StockAuditService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/audits")
@Tag(
        name = "Stock Audit History",
        description = "Inventory stock movement audit history APIs"
)
public class StockAuditController {

    private final StockAuditService stockAuditService;

    public StockAuditController(StockAuditService stockAuditService) {
        this.stockAuditService = stockAuditService;
    }

    @GetMapping
    @Operation(summary = "Get all stock audit records")
    public ResponseEntity<List<StockAuditResponse>> getAllAudits() {
        return ResponseEntity.ok(
                stockAuditService.getAllStockAudits());
    }

    @GetMapping("/{movementId}")
    @Operation(summary = "Get stock audit by movement ID")
    public ResponseEntity<StockAuditResponse> getById(
            @PathVariable Long movementId) {
        return ResponseEntity.ok(
                stockAuditService.getStockAuditById(movementId));
    }

    @GetMapping("/balance/{balanceId}")
    @Operation(summary = "Get audit history by inventory balance")
    public ResponseEntity<List<StockAuditResponse>> getByBalance(
            @PathVariable Long balanceId) {
        return ResponseEntity.ok(
                stockAuditService.getAuditHistoryByBalance(balanceId));
    }

    @GetMapping("/sku/{sku}")
    @Operation(summary = "Get audit history by SKU")
    public ResponseEntity<List<StockAuditResponse>> getBySku(
            @PathVariable String sku) {
        return ResponseEntity.ok(
                stockAuditService.getAuditHistoryBySku(sku));
    }

    @GetMapping("/movement-type/{movementType}")
    @Operation(summary = "Get audit history by movement type")
    public ResponseEntity<List<StockAuditResponse>> getByMovementType(
            @PathVariable StockMovementType movementType) {
        return ResponseEntity.ok(
                stockAuditService.getAuditHistoryByMovementType(
                        movementType));
    }

    @GetMapping("/reference/{referenceId}")
    @Operation(summary = "Get audit history by reference ID")
    public ResponseEntity<List<StockAuditResponse>> getByReference(
            @PathVariable String referenceId) {
        return ResponseEntity.ok(
                stockAuditService.getAuditHistoryByReferenceId(referenceId));
    }
}
