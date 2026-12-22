package com.revocart.reporting.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.reporting.service.BusinessReportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "02 - Admin Business Report", description = "Manages Admin Business Report operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/reports")
@PreAuthorize("hasAnyAuthority('ANALYTICS_SALES_READ', 'ANALYTICS_INVENTORY_READ', 'ANALYTICS_REPAIR_READ', 'ANALYTICS_SUPPORT_READ', 'ANALYTICS_FINANCE_READ', 'REPORT_EXPORT', 'REPORT_READ')")
public class AdminBusinessReportController {

    private final BusinessReportService reportService;

    public AdminBusinessReportController(BusinessReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/{reportType}")
    public ResponseEntity<Map<String, Object>> report(
            @PathVariable String reportType,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID storeId,
            @RequestParam(defaultValue = "false") boolean persist) {
        Map<String, Object> result = persist
                ? reportService.generateAndStore(reportType, from, to, categoryId, storeId)
                : reportService.report(reportType, from, to, categoryId, storeId);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/snapshots/history")
    public ResponseEntity<List<Map<String, Object>>> history(
            @RequestParam(required = false) String reportType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reportService.history(reportType, page, size));
    }

    @Operation(summary = "Export")
    @GetMapping("/{reportType}/export")
    public ResponseEntity<byte[]> export(
            @PathVariable String reportType,
            @RequestParam String format,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID storeId) {
        com.revocart.reporting.dto.response.ExportFile file = reportService.export(reportType, format, from, to, categoryId, storeId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.bytes());
    }
}
