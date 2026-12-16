package com.revocart.supportnotification.controller;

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

@RestController
public class ReturnsController {

    private final ReturnsService returnsService;

    public ReturnsController(ReturnsService returnsService) {
        this.returnsService = returnsService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @PostMapping("/api/v1/returns")
    public ResponseEntity<ReturnsService.ReturnDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody ReturnsService.CreateReturnRequest request) {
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
    @GetMapping("/api/v1/returns/{id}")
    public ResponseEntity<ReturnsService.ReturnDetail> getOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @PostMapping("/api/v1/returns/{id}/cancel")
    public ResponseEntity<ReturnsService.ReturnDetail> cancelOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.cancelOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @GetMapping("/api/v1/return-policies/effective")
    public ResponseEntity<ReturnsService.ReturnPolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(returnsService.getEffectivePolicy(categoryId, date));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/return-policies")
    public ResponseEntity<List<ReturnsService.ReturnPolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(returnsService.listPolicies(categoryId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/return-policies")
    public ResponseEntity<ReturnsService.ReturnPolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody ReturnsService.ReturnPolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnsService.createPolicy(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/return-policies/{id}/active")
    public ResponseEntity<ReturnsService.ReturnPolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(returnsService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/returns")
    public ResponseEntity<Map<String, Object>> listAdmin(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(returnsService.listAdmin(status, orderId, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/returns/{id}")
    public ResponseEntity<ReturnsService.ReturnDetail> getAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getAdmin(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/returns/{id}/pickup")
    public ResponseEntity<ReturnsService.ReturnDetail> schedulePickup(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody ReturnsService.SchedulePickupRequest request) {
        return ResponseEntity.ok(returnsService.schedulePickup(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/returns/{id}/received")
    public ResponseEntity<ReturnsService.ReturnDetail> markReceived(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        String note = body == null || body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(returnsService.markReceived(actor(jwt), id, note));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/returns/{id}/inspections")
    public ResponseEntity<ReturnsService.ReturnDetail> inspect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody ReturnsService.InspectionRequest request) {
        return ResponseEntity.ok(returnsService.inspect(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/returns/{id}/decision")
    public ResponseEntity<ReturnsService.ReturnDetail> decide(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody ReturnsService.DecisionRequest request) {
        return ResponseEntity.ok(returnsService.decide(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/returns/{id}/refund")
    public ResponseEntity<ReturnsService.ReturnDetail> processRefund(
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
