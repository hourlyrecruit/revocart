package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.service.ReturnsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "04 - Returns", description = "Manages Returns operations for this service.")
@RestController
public class ReturnsController {

    private final ReturnsService returnsService;

    public ReturnsController(ReturnsService returnsService) {
        this.returnsService = returnsService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create")
    @PostMapping("/api/v1/returns")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnsService.createReturn(UUID.fromString(jwt.getSubject()), request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/returns")
    public ResponseEntity<Map<String, Object>> listOwn(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(returnsService.listOwn(UUID.fromString(jwt.getSubject()), page, size));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own")
    @GetMapping("/api/v1/returns/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> getOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own")
    @PostMapping("/api/v1/returns/{id}/cancel")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> cancelOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.cancelOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @Operation(summary = "Effective policy")
    @GetMapping("/api/v1/return-policies/effective")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(returnsService.getEffectivePolicy(categoryId, date));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List policies")
    @GetMapping("/api/v1/admin/return-policies")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.ReturnPolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(returnsService.listPolicies(categoryId));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create policy")
    @PostMapping("/api/v1/admin/return-policies")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.ReturnPolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnsService.createPolicy(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set policy active")
    @PostMapping("/api/v1/admin/return-policies/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(returnsService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @GetMapping("/api/v1/admin/returns")
    public ResponseEntity<Map<String, Object>> listAdmin(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(returnsService.listAdmin(status, orderId, page, size));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get admin")
    @GetMapping("/api/v1/admin/returns/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> getAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getAdmin(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Schedule pickup")
    @PostMapping("/api/v1/admin/returns/{id}/pickup")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> schedulePickup(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.SchedulePickupRequest request) {
        return ResponseEntity.ok(returnsService.schedulePickup(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Mark received")
    @PostMapping("/api/v1/admin/returns/{id}/received")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> markReceived(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        String note = body == null || body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(returnsService.markReceived(actor(jwt), id, note));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Inspect")
    @PostMapping("/api/v1/admin/returns/{id}/inspections")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> inspect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.InspectionRequest request) {
        return ResponseEntity.ok(returnsService.inspect(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Decide")
    @PostMapping("/api/v1/admin/returns/{id}/decision")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> decide(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.DecisionRequest request) {
        return ResponseEntity.ok(returnsService.decide(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Process refund")
    @PostMapping("/api/v1/admin/returns/{id}/refund")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> processRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.processRefund(actor(jwt), id));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
