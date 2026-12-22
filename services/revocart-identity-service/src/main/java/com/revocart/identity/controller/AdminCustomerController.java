package com.revocart.identity.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.service.AdminCustomerService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "03 - Admin Customer", description = "Manages Admin Customer operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/customers")
public class AdminCustomerController {

    private final AdminCustomerService adminCustomerService;

    public AdminCustomerController(AdminCustomerService adminCustomerService) {
        this.adminCustomerService = adminCustomerService;
    }

    @PreAuthorize("hasAnyAuthority('IDENTITY_STAFF_CREATE', 'IDENTITY_PERM_MANAGE', 'IDENTITY_USER_STATUS', 'IDENTITY_ROLE_PERM_READ', 'IDENTITY_ROLE_PERM_MANAGE', 'IDENTITY_OUTBOX_READ', 'IDENTITY_OUTBOX_REPLAY')")
    @Operation(summary = "List customers")
    @GetMapping
    public ResponseEntity<AdminCustomerService.CustomerPage> listCustomers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminCustomerService.listCustomers(query, status, page, size));
    }
}
