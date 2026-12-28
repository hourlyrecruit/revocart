package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.AdminCustomerService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "03 - Admin Customer", description = "Manages customer listing operations for identity administration.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/customers")
public class AdminCustomerController {

    private final AdminCustomerService adminCustomerService;

    public AdminCustomerController(AdminCustomerService adminCustomerService) {
        this.adminCustomerService = adminCustomerService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Customer page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminCustomerService.CustomerPage.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs one of the listed identity permissions.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('IDENTITY_STAFF_CREATE', 'IDENTITY_PERM_MANAGE', 'IDENTITY_USER_STATUS', 'IDENTITY_ROLE_PERM_READ', 'IDENTITY_ROLE_PERM_MANAGE', 'IDENTITY_OUTBOX_READ', 'IDENTITY_OUTBOX_REPLAY')")
    @Operation(summary = "List customers",
            description = """
                    PURPOSE:
                    Returns a page of user accounts that have the BUYER role.

                    WHAT THIS API DOES:
                    Filters customers by name, email, phone, or account status and returns a sorted page.

                    WHEN TO USE:
                    Use when an authorized administrator needs to browse or search customers.

                    IMPORTANT BUSINESS RULES:
                    - Only accounts with the BUYER role are included.
                    - Page size is capped at 100.
                    - Results are sorted by creation date, newest first.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and one of the listed identity permissions.
                    """)
    @GetMapping
    public ResponseEntity<AdminCustomerService.CustomerPage> listCustomers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminCustomerService.listCustomers(query, status, page, size));
    }
}