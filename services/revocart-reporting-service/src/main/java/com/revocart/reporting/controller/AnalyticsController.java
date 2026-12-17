package com.revocart.reporting.controller;

import com.revocart.reporting.dto.AnalyticsDtos.*;
import com.revocart.reporting.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/analytics")
@Tag(name = "Analytics", description = "Read-model summaries (Module 10)")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/sales/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_SALES_READ')")
    @Operation(summary = "Sales summary: operational estimates and reconciled financials, kept separate")
    public SalesSummaryResponse sales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String currency) {
        return analyticsService.sales(fromDate, toDate, currency);
    }

    @GetMapping("/inventory/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_INVENTORY_READ')")
    @Operation(summary = "Inventory and refurbishment summary")
    public InventorySummaryResponse inventory(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return analyticsService.inventory(fromDate, toDate);
    }

    @GetMapping("/repairs/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_REPAIR_READ')")
    @Operation(summary = "Repair operations summary")
    public RepairSummaryResponse repairs(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return analyticsService.repairs(fromDate, toDate);
    }

    @GetMapping("/support/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_SUPPORT_READ')")
    @Operation(summary = "Support SLA summary")
    public SupportSummaryResponse support(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return analyticsService.support(fromDate, toDate);
    }

    @GetMapping("/partners/{partnerId}/settlement-summary")
    @PreAuthorize("hasAuthority('ANALYTICS_FINANCE_READ')")
    @Operation(summary = "Procurement and payout summary for one partner")
    public PartnerSettlementSummaryResponse partnerSettlement(@PathVariable UUID partnerId) {
        return analyticsService.partnerSettlement(partnerId);
    }
}
