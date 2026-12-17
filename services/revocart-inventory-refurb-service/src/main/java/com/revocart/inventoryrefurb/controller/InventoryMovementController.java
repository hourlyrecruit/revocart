
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.InventoryMovementResponse;
import com.revocart.inventoryrefurb.entity.StockMovementType;
import com.revocart.inventoryrefurb.service.InventoryMovementService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/movements")
@Tag(
        name = "Inventory Movement & Audit",
        description = "APIs for retrieving inventory stock movement history and audit records"
)
public class InventoryMovementController {

    private final InventoryMovementService movementService;

    public InventoryMovementController(
            InventoryMovementService movementService) {
        this.movementService = movementService;
    }

    @GetMapping
    @Operation(
            summary = "Get all inventory movements",
            description = "Retrieves all inventory movement and audit records in descending creation order."
    )
    public ResponseEntity<List<InventoryMovementResponse>>
    getAllMovements() {

        return ResponseEntity.ok(
                movementService.getAllMovements()
        );
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get inventory movement by ID",
            description = "Retrieves a specific inventory movement using its unique ID."
    )
    public ResponseEntity<InventoryMovementResponse>
    getMovementById(@PathVariable Long id) {

        return ResponseEntity.ok(
                movementService.getMovementById(id)
        );
    }

    @GetMapping("/balance/{balanceId}")
    @Operation(
            summary = "Get movement history by inventory balance",
            description = "Retrieves all stock movement records associated with a specific inventory balance."
    )
    public ResponseEntity<List<InventoryMovementResponse>>
    getMovementsByInventoryBalanceId(
            @PathVariable Long balanceId) {

        return ResponseEntity.ok(
                movementService.getMovementsByInventoryBalanceId(balanceId)
        );
    }

    @GetMapping("/type/{type}")
    @Operation(
            summary = "Get movements by type",
            description = "Retrieves inventory movement records filtered by movement type, such as STOCK_RECEIVED or STOCK_ADJUSTED."
    )
    public ResponseEntity<List<InventoryMovementResponse>>
    getMovementsByType(@PathVariable StockMovementType type) {

        return ResponseEntity.ok(
                movementService.getMovementsByType(type)
        );
    }
    @GetMapping("/reference/{referenceId}")
    @Operation(
            summary = "Get movements by reference ID",
            description = "Retrieves inventory movements associated with an order, transfer, or other reference."
    )
    public ResponseEntity<List<InventoryMovementResponse>>
    getMovementsByReferenceId(@PathVariable String referenceId) {

        return ResponseEntity.ok(
                movementService.getMovementsByReferenceId(referenceId)
        );
    }

    @GetMapping("/balance/{balanceId}/type/{type}")
    @Operation(
            summary = "Get movements by balance and type",
            description = "Retrieves movements for a specific inventory balance filtered by movement type."
    )
    public ResponseEntity<List<InventoryMovementResponse>>
    getMovementsByBalanceAndType(
            @PathVariable Long balanceId,
            @PathVariable StockMovementType type) {

        return ResponseEntity.ok(
                movementService.getMovementsByBalanceAndType(balanceId, type)
        );
    }
}
