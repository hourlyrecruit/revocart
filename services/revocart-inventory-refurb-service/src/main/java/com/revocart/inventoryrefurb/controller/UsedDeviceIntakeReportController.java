
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.UsedDeviceIntakeReportResponse;
import com.revocart.inventoryrefurb.service.UsedDeviceIntakeReportService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/used-intake-reports")
@Tag(
        name = "Used Device Intake Reports",
        description = "Reports for used device intake status, source and condition"
)
public class UsedDeviceIntakeReportController {

    private final UsedDeviceIntakeReportService reportService;

    public UsedDeviceIntakeReportController(
            UsedDeviceIntakeReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Get used device intake report",
            description = "Returns total intake records grouped by intake "
                    + "status, source type and device condition"
    )
    public ResponseEntity<UsedDeviceIntakeReportResponse> getIntakeReport() {

        return ResponseEntity.ok(
                reportService.getIntakeReport()
        );
    }
}
