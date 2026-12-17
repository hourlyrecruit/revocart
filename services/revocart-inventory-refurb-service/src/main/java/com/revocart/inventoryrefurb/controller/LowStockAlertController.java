
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.LowStockAlertResponse;
import com.revocart.inventoryrefurb.service.LowStockAlertService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/low-stock")
@Tag(
        name = "Low Stock Alerts",
        description = "APIs for identifying inventory balances with low available stock"
)
public class LowStockAlertController {

    private final LowStockAlertService lowStockAlertService;

    public LowStockAlertController(
            LowStockAlertService lowStockAlertService) {
        this.lowStockAlertService = lowStockAlertService;
    }

    @GetMapping
    @Operation(
            summary = "Get low stock alerts",
            description = "Returns inventory balances whose available "
                    + "quantity is less than or equal to the specified threshold"
    )
    public ResponseEntity<List<LowStockAlertResponse>> getLowStockAlerts(

            @Parameter(description = "Maximum available stock threshold")
            @RequestParam(defaultValue = "5")
            Integer threshold) {

        List<LowStockAlertResponse> response =
                lowStockAlertService.getLowStockAlerts(threshold);

        return ResponseEntity.ok(response);
    }
}
