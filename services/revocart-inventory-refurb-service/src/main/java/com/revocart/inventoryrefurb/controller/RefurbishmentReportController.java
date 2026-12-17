
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.RefurbishmentReportResponse;
import com.revocart.inventoryrefurb.service.RefurbishmentReportService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/inventory/refurbishment-reports")
@Tag(
        name = "Refurbishment Reports",
        description = "APIs for refurbishment statistics and reports"
)
public class RefurbishmentReportController {

    private final RefurbishmentReportService reportService;

    public RefurbishmentReportController(
            RefurbishmentReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Get overall refurbishment report",
            description = "Returns overall refurbishment job statistics, "
                    + "attempt counts, retry counts, success rate, "
                    + "failure rate and grade-wise statistics"
    )
    public ResponseEntity<RefurbishmentReportResponse> getOverallReport() {

        RefurbishmentReportResponse response =
                reportService.getOverallReport();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/date-range")
    @Operation(
            summary = "Get refurbishment report by date range",
            description = "Returns refurbishment statistics for jobs "
                    + "created within the specified date range"
    )
    public ResponseEntity<RefurbishmentReportResponse> getReportByDateRange(

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant endDate) {

        RefurbishmentReportResponse response =
                reportService.getReportByDateRange(startDate, endDate);

        return ResponseEntity.ok(response);
    }
}
