package com.revocart.reporting.controller;

import com.revocart.reporting.service.ReportingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAnalyticsController {

    private final ReportingService reportingService;

    public AdminAnalyticsController(ReportingService reportingService) {
        this.reportingService = reportingService;
    }

    @GetMapping("/analytics/overview")
    public ResponseEntity<ReportingService.Overview> overview() {
        return ResponseEntity.ok(reportingService.overview());
    }

    @GetMapping("/analytics/customers")
    public ResponseEntity<ReportingService.Section> customers() {
        return ResponseEntity.ok(reportingService.customers());
    }

    @GetMapping("/analytics/catalog")
    public ResponseEntity<ReportingService.Section> catalog() {
        return ResponseEntity.ok(reportingService.catalog());
    }

    @GetMapping("/analytics/inventory")
    public ResponseEntity<ReportingService.Section> inventory() {
        return ResponseEntity.ok(reportingService.inventory());
    }

    @GetMapping("/analytics/orders")
    public ResponseEntity<ReportingService.Section> orders() {
        return ResponseEntity.ok(reportingService.orders());
    }

    @GetMapping("/analytics/payments")
    public ResponseEntity<ReportingService.Section> payments() {
        return ResponseEntity.ok(reportingService.payments());
    }

    @GetMapping("/analytics/acquisitions")
    public ResponseEntity<ReportingService.Section> acquisitions() {
        return ResponseEntity.ok(reportingService.acquisitions());
    }

    @GetMapping("/analytics/support")
    public ResponseEntity<ReportingService.Section> support() {
        return ResponseEntity.ok(reportingService.support());
    }

    @GetMapping("/analytics/notifications")
    public ResponseEntity<ReportingService.Section> notifications() {
        return ResponseEntity.ok(reportingService.notifications());
    }

    @GetMapping("/reports/overview")
    public ResponseEntity<ReportingService.Overview> reportOverview() {
        return ResponseEntity.ok(reportingService.overview());
    }
}
