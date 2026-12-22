package com.revocart.reporting.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.reporting.service.ReportingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "01 - Admin Analytics", description = "Manages Admin Analytics operations for this service.")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyAuthority('ANALYTICS_SALES_READ', 'ANALYTICS_INVENTORY_READ', 'ANALYTICS_REPAIR_READ', 'ANALYTICS_SUPPORT_READ', 'ANALYTICS_FINANCE_READ', 'REPORT_EXPORT', 'REPORT_READ')")
public class AdminAnalyticsController {

    private final ReportingService reportingService;

    public AdminAnalyticsController(ReportingService reportingService) {
        this.reportingService = reportingService;
    }

    @Operation(summary = "Overview")
    @GetMapping("/analytics/overview")
    public ResponseEntity<com.revocart.reporting.dto.response.Overview> overview() {
        return ResponseEntity.ok(reportingService.overview());
    }

    @Operation(summary = "Customers")
    @GetMapping("/analytics/customers")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> customers() {
        return ResponseEntity.ok(reportingService.customers());
    }

    @Operation(summary = "Catalog")
    @GetMapping("/analytics/catalog")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> catalog() {
        return ResponseEntity.ok(reportingService.catalog());
    }

    @Operation(summary = "Inventory")
    @GetMapping("/analytics/inventory")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> inventory() {
        return ResponseEntity.ok(reportingService.inventory());
    }

    @Operation(summary = "Orders")
    @GetMapping("/analytics/orders")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> orders() {
        return ResponseEntity.ok(reportingService.orders());
    }

    @Operation(summary = "Payments")
    @GetMapping("/analytics/payments")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> payments() {
        return ResponseEntity.ok(reportingService.payments());
    }

    @Operation(summary = "Acquisitions")
    @GetMapping("/analytics/acquisitions")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> acquisitions() {
        return ResponseEntity.ok(reportingService.acquisitions());
    }

    @Operation(summary = "Support")
    @GetMapping("/analytics/support")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> support() {
        return ResponseEntity.ok(reportingService.support());
    }

    @Operation(summary = "Notifications")
    @GetMapping("/analytics/notifications")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> notifications() {
        return ResponseEntity.ok(reportingService.notifications());
    }

    @Operation(summary = "Report overview")
    @GetMapping("/reports/overview")
    public ResponseEntity<com.revocart.reporting.dto.response.Overview> reportOverview() {
        return ResponseEntity.ok(reportingService.overview());
    }
}
