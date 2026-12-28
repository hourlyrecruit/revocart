package com.revocart.reporting.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.reporting.exception.ErrorResponse;
import com.revocart.reporting.service.ReportingService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "01 - Admin Analytics", description = "Manages Admin Analytics operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyAuthority('ANALYTICS_SALES_READ', 'ANALYTICS_INVENTORY_READ', 'ANALYTICS_REPAIR_READ', 'ANALYTICS_SUPPORT_READ', 'ANALYTICS_FINANCE_READ', 'REPORT_EXPORT', 'REPORT_READ')")
public class AdminAnalyticsController {

    private final ReportingService reportingService;

    public AdminAnalyticsController(ReportingService reportingService) {
        this.reportingService = reportingService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Overview returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Overview.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Overview", description = "PURPOSE: Returns the analytics overview. WHAT: Combines all live analytics sections from the owning services. WHEN: When staff opens the analytics dashboard. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/overview")
    public ResponseEntity<com.revocart.reporting.dto.response.Overview> overview() {
        return ResponseEntity.ok(reportingService.overview());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Customer analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Customers", description = "PURPOSE: Returns customer analytics. WHAT: Returns live customer statistics from the identity service. WHEN: When staff reviews customer data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/customers")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> customers() {
        return ResponseEntity.ok(reportingService.customers());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Catalog analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Catalog", description = "PURPOSE: Returns catalog analytics. WHAT: Returns live catalog statistics from the catalog search service. WHEN: When staff reviews catalog data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/catalog")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> catalog() {
        return ResponseEntity.ok(reportingService.catalog());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventory analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Inventory", description = "PURPOSE: Returns inventory analytics. WHAT: Returns live inventory statistics from the inventory and refurbishment service. WHEN: When staff reviews inventory data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/inventory")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> inventory() {
        return ResponseEntity.ok(reportingService.inventory());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Orders", description = "PURPOSE: Returns order analytics. WHAT: Returns live order statistics from the order fulfillment service. WHEN: When staff reviews order data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/orders")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> orders() {
        return ResponseEntity.ok(reportingService.orders());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Payments", description = "PURPOSE: Returns payment analytics. WHAT: Returns live payment statistics from the payment service. WHEN: When staff reviews payment data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/payments")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> payments() {
        return ResponseEntity.ok(reportingService.payments());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Acquisition analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Acquisitions", description = "PURPOSE: Returns acquisition analytics. WHAT: Returns live acquisition statistics from the operations service. WHEN: When staff reviews acquisition data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/acquisitions")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> acquisitions() {
        return ResponseEntity.ok(reportingService.acquisitions());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Support", description = "PURPOSE: Returns support analytics. WHAT: Returns live support statistics from the support and notification service. WHEN: When staff reviews support data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/support")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> support() {
        return ResponseEntity.ok(reportingService.support());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification analytics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Section.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Notifications", description = "PURPOSE: Returns notification analytics. WHAT: Returns live notification statistics from the support and notification service. WHEN: When staff reviews notification data. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/analytics/notifications")
    public ResponseEntity<com.revocart.reporting.dto.response.Section> notifications() {
        return ResponseEntity.ok(reportingService.notifications());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Report overview returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.reporting.dto.response.Overview.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an analytics or reporting authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Report overview", description = "PURPOSE: Returns the report overview. WHAT: Combines all live analytics sections from the owning services. WHEN: When staff opens the reports dashboard. AUTHORIZATION: Bearer token with an analytics or reporting authority.")
    @GetMapping("/reports/overview")
    public ResponseEntity<com.revocart.reporting.dto.response.Overview> reportOverview() {
        return ResponseEntity.ok(reportingService.overview());
    }
}
