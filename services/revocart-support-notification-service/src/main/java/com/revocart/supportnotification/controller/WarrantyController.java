package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.exception.ErrorResponse;
import com.revocart.supportnotification.service.WarrantyService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty entitlements returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.EntitlementResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Entitlements", description = "PURPOSE: Lists the caller's warranty entitlements. WHAT: Returns all warranty entitlements for the buyer. WHEN: When a buyer reviews warranty coverage. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/api/v1/warranty/entitlements")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.EntitlementResponse>> entitlements(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(warrantyService.listOwnEntitlements(UUID.fromString(jwt.getSubject())));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Warranty claim created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ENTITLEMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "WARRANTY_EXPIRED or OPEN_WARRANTY_CLAIM_EXISTS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create claim", description = "PURPOSE: Creates a warranty claim. WHAT: Validates and stores the claim. WHEN: When a buyer reports a warranty issue. AUTHORIZATION: Bearer token with the BUYER role.")
    @PostMapping("/api/v1/warranty/claims")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> createClaim(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateClaimRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createClaim(UUID.fromString(jwt.getSubject()), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claims returned."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own claims", description = "PURPOSE: Lists the caller's warranty claims. WHAT: Returns a page of claims. WHEN: When a buyer reviews warranty claims. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/api/v1/warranty/claims")
    public ResponseEntity<Map<String, Object>> listOwnClaims(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(warrantyService.listOwnClaims(UUID.fromString(jwt.getSubject()), page, size));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claim returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own claim", description = "PURPOSE: Gets one of the caller's warranty claims. WHAT: Checks ownership and loads the claim. WHEN: When a buyer opens a claim. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/api/v1/warranty/claims/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> getOwnClaim(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getOwnClaim(UUID.fromString(jwt.getSubject()), id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Effective warranty policy returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PolicyResponse.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_POLICY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Effective policy", description = "PURPOSE: Gets the effective warranty policy. WHAT: Finds the policy for a category and date. WHEN: When a client needs warranty terms. AUTHORIZATION: Requires a valid bearer token.")
    @GetMapping("/api/v1/warranty/policies/effective")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(warrantyService.effectivePolicy(categoryId, date));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty policies returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PolicyResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List policies", description = "PURPOSE: Lists warranty policies. WHAT: Filters by category. WHEN: When staff reviews warranty policies. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.PolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(warrantyService.listPolicies(categoryId));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Warranty policy created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PolicyResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create policy", description = "PURPOSE: Creates a warranty policy. WHAT: Validates and stores the policy. WHEN: When staff adds a warranty policy. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/policies")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.PolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warrantyService.createPolicy(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty policy active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PolicyResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_POLICY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set policy active", description = "PURPOSE: Activates or deactivates a warranty policy. WHAT: Updates the active flag. WHEN: When staff enables or disables a policy. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/policies/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claims returned."),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List admin claims", description = "PURPOSE: Lists warranty claims for staff. WHAT: Filters by status. WHEN: When staff reviews warranty claims. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/warranty/claims")
    public ResponseEntity<Map<String, Object>> listAdminClaims(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(warrantyService.listAdminClaims(status, page, size));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claim returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get admin claim", description = "PURPOSE: Gets one warranty claim for staff. WHAT: Loads full claim details. WHEN: When staff opens a claim. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/warranty/claims/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> getAdminClaim(@PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.getAdminClaim(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty appointment scheduled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_APPOINTMENT_MODE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_CLAIM_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Schedule appointment", description = "PURPOSE: Schedules a warranty appointment. WHAT: Validates and stores the appointment. WHEN: When staff arranges a claim visit. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/appointments")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> scheduleAppointment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.AppointmentRequest request) {
        return ResponseEntity.ok(warrantyService.scheduleAppointment(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty inspection recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INSPECTION_OUTCOME.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_CLAIM_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Record inspection", description = "PURPOSE: Records a warranty inspection. WHAT: Validates and stores inspection results. WHEN: When staff inspects a claimed device. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/inspection")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> recordInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.InspectionRequest request) {
        return ResponseEntity.ok(warrantyService.recordInspection(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claim resolved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_RESOLUTION, VALIDATION_FAILED or ADDITIONAL_CHARGE_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_CLAIM_TRANSITION or INSPECTION_REQUIRED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Resolve", description = "PURPOSE: Resolves a warranty claim. WHAT: Validates and stores the resolution. WHEN: When staff finishes a claim. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/resolution")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> resolve(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.ResolutionRequest request) {
        return ResponseEntity.ok(warrantyService.resolveClaim(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Additional charge updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_CHARGE_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ADDITIONAL_CHARGE_NOT_REQUIRED or ADDITIONAL_CHARGE_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Update additional charge", description = "PURPOSE: Updates a claim additional charge. WHAT: Sets the charge status. WHEN: When staff manages extra claim charges. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/additional-charge")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> updateAdditionalCharge(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(warrantyService.updateAdditionalCharge(actor(jwt), id,
                body.get("status") == null ? null : String.valueOf(body.get("status"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty refund processed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND, ENTITLEMENT_NOT_FOUND or PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "REFUND_NOT_READY, REFUND_AMOUNT_REQUIRED or REFUND_CONFLICT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "REFUND_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Process refund", description = "PURPOSE: Processes a warranty refund. WHAT: Creates a refund through the payment service and updates the claim. WHEN: When staff refunds a warranty claim. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/refund")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> processRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.processRefund(actor(jwt), id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty cost recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ADDITIONAL_CHARGE_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Record cost", description = "PURPOSE: Records a claim cost. WHAT: Validates and stores cost details. WHEN: When staff records warranty repair costs. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/cost")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> recordCost(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.CostRequest request) {
        return ResponseEntity.ok(warrantyService.recordCost(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty claim closed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ClaimDetail.class))),
            @ApiResponse(responseCode = "404", description = "WARRANTY_CLAIM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "CLAIM_NOT_CLOSABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Close", description = "PURPOSE: Closes a warranty claim. WHAT: Moves the claim to closed state. WHEN: When staff closes a completed claim. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/warranty/claims/{id}/close")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ClaimDetail> close(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(warrantyService.closeClaim(actor(jwt), id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warranty report returned."),
            @ApiResponse(responseCode = "400", description = "INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Report", description = "PURPOSE: Builds a warranty report. WHAT: Aggregates claims by date range. WHEN: When staff reviews warranty metrics. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/warranty/reports")
    public ResponseEntity<Map<String, Object>> report(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(warrantyService.report(from, to));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Internal warranty report returned."),
            @ApiResponse(responseCode = "400", description = "INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Internal report", description = "PURPOSE: Returns a warranty report to internal services. WHAT: Aggregates claims by date range. WHEN: When an internal service needs warranty metrics. AUTHORIZATION: Internal service; requires the X-Internal-Token header.")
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

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Warranty entitlement created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.EntitlementResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ENTITLEMENT_EXISTS or WARRANTY_POLICY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create entitlement", description = "PURPOSE: Creates a warranty entitlement. WHAT: Validates and stores the entitlement. WHEN: When an internal service grants warranty coverage. AUTHORIZATION: Internal service; requires the X-Internal-Token header.")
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
