package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "06 - Warranty", description = "Manages Warranty operations for this service.")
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
    @Operation(summary = "Entitlements")
    @GetMapping("/api/v1/warranty/entitlements")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.EntitlementResponse>> entitlements(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(warrantyService.listOwnEntitlements(UUID.fromString(jwt.getSubject())));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create claim")
    @PostMapping("/api/v1/warranty/claims")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> createClaim(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateClaimRequest request) {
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
    @Operation(summary = "Get own claim")
    @GetMapping("/api/v1/warranty/claims/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> getOwnClaim(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getOwnClaim(UUID.fromString(jwt.getSubject()), id));
    }

    @Operation(summary = "Effective policy")
    @GetMapping("/api/v1/warranty/policies/effective")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(warrantyService.effectivePolicy(categoryId, date));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List policies")
    @GetMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.PolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(warrantyService.listPolicies(categoryId));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create policy")
    @PostMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.PolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createPolicy(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set policy active")
    @PostMapping("/api/v1/admin/warranty/policies/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @GetMapping("/api/v1/admin/warranty/claims")
    public ResponseEntity<Map<String, Object>> listAdminClaims(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(warrantyService.listAdminClaims(status, page, size));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get admin claim")
    @GetMapping("/api/v1/admin/warranty/claims/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> getAdminClaim(@PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getAdminClaim(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Schedule appointment")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/appointments")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> scheduleAppointment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.AppointmentRequest request) {
        return ResponseEntity.ok(warrantyService.scheduleAppointment(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Record inspection")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/inspection")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> recordInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.InspectionRequest request) {
        return ResponseEntity.ok(warrantyService.recordInspection(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Resolve")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/resolution")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> resolve(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.ResolutionRequest request) {
        return ResponseEntity.ok(warrantyService.resolveClaim(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Update additional charge")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/additional-charge")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> updateAdditionalCharge(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.updateAdditionalCharge(actor(jwt), id,
                body.get("status") == null ? null : String.valueOf(body.get("status"))));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Process refund")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/refund")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> processRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.processRefund(actor(jwt), id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Record cost")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/cost")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> recordCost(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.CostRequest request) {
        return ResponseEntity.ok(warrantyService.recordCost(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Close")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/close")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> close(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.closeClaim(actor(jwt), id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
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

    @Operation(summary = "Create entitlement")
    @PostMapping("/internal/v1/warranty/entitlements")
    public ResponseEntity<com.revocart.supportnotification.dto.response.EntitlementResponse> createEntitlement(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody com.revocart.supportnotification.dto.request.EntitlementRequest request) {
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
