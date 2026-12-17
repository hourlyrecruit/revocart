
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.InventoryRefurbDashboardResponse;
import com.revocart.inventoryrefurb.service.InventoryRefurbDashboardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/dashboard")
@Tag(
        name = "Inventory & Refurbishment Dashboard",
        description = "Combined inventory and refurbishment dashboard APIs"
)
public class InventoryRefurbDashboardController {

    private final InventoryRefurbDashboardService dashboardService;

    public InventoryRefurbDashboardController(
            InventoryRefurbDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Get inventory and refurbishment dashboard summary",
            description = "Returns inventory balances, stock quantities, "
                    + "inventory unit statuses and refurbishment job statistics"
    )
    public ResponseEntity<InventoryRefurbDashboardResponse> getDashboardSummary() {

        InventoryRefurbDashboardResponse response =
                dashboardService.getDashboardSummary();

        return ResponseEntity.ok(response);
    }
}
