package com.revocart.supportnotification.controller;

import com.revocart.supportnotification.service.WarrantyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class WarrantyController {

    private final WarrantyService warrantyService;
    private final String internalToken;

    public WarrantyController(WarrantyService warrantyService,
                              @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.warrantyService = warrantyService;
        this.internalToken = internalToken;
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/warranty/entitlements")
    public ResponseEntity<List<WarrantyService.EntitlementResponse>> entitlements(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(warrantyService.listOwnEntitlements(UUID.fromString(jwt.getSubject())));
    }

    @PreAuthorize("hasRole('BUYER')")
    @PostMapping("/api/v1/warranty/claims")
    public ResponseEntity<WarrantyService.ClaimDetail> createClaim(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody WarrantyService.CreateClaimRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createClaim(UUID.fromString(jwt.getSubject()), request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/warranty/claims")
    public ResponseEntity<Map<String, Object>> listOwnClaims(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(warrantyService.listOwnClaims(UUID.fromString(jwt.getSubject()), page, size));
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/warranty/claims/{id}")
    public ResponseEntity<WarrantyService.ClaimDetail> getOwnClaim(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getOwnClaim(UUID.fromString(jwt.getSubject()), id));
    }

    @GetMapping("/api/v1/warranty/policies/effective")
    public ResponseEntity<WarrantyService.PolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(warrantyService.effectivePolicy(categoryId, date));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<List<WarrantyService.PolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(warrantyService.listPolicies(categoryId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<WarrantyService.PolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody WarrantyService.PolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createPolicy(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/policies/{id}/active")
    public ResponseEntity<WarrantyService.PolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/warranty/claims")
    public ResponseEntity<Map<String, Object>> listAdminClaims(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(warrantyService.listAdminClaims(status, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/warranty/claims/{id}")
    public ResponseEntity<WarrantyService.ClaimDetail> getAdminClaim(@PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getAdminClaim(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/appointments")
    public ResponseEntity<WarrantyService.ClaimDetail> scheduleAppointment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody WarrantyService.AppointmentRequest request) {
        return ResponseEntity.ok(warrantyService.scheduleAppointment(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/inspection")
    public ResponseEntity<WarrantyService.ClaimDetail> recordInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody WarrantyService.InspectionRequest request) {
        return ResponseEntity.ok(warrantyService.recordInspection(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/resolution")
    public ResponseEntity<WarrantyService.ClaimDetail> resolve(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody WarrantyService.ResolutionRequest request) {
        return ResponseEntity.ok(warrantyService.resolveClaim(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/additional-charge")
    public ResponseEntity<WarrantyService.ClaimDetail> updateAdditionalCharge(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.updateAdditionalCharge(actor(jwt), id,
                body.get("status") == null ? null : String.valueOf(body.get("status"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/refund")
    public ResponseEntity<WarrantyService.ClaimDetail> processRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.processRefund(actor(jwt), id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/cost")
    public ResponseEntity<WarrantyService.ClaimDetail> recordCost(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody WarrantyService.CostRequest request) {
        return ResponseEntity.ok(warrantyService.recordCost(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/close")
    public ResponseEntity<WarrantyService.ClaimDetail> close(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.closeClaim(actor(jwt), id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/warranty/reports")
    public ResponseEntity<Map<String, Object>> report(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(warrantyService.report(from, to));
    }

    @GetMapping("/internal/v1/warranty/reports")
    public ResponseEntity<Map<String, Object>> internalReport(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        if (token == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new com.revocart.supportnotification.exception.ApiException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID",
                    "Internal service token is invalid.");
        }
        return ResponseEntity.ok(warrantyService.report(from, to));
    }

    @PostMapping("/internal/v1/warranty/entitlements")
    public ResponseEntity<WarrantyService.EntitlementResponse> createEntitlement(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody WarrantyService.EntitlementRequest request) {
        if (token == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new com.revocart.supportnotification.exception.ApiException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID",
                    "Internal service token is invalid.");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createEntitlementInternal(request));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
