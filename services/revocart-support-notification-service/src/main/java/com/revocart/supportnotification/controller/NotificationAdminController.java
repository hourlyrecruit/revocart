package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.service.NotificationDeliveryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "03 - Notification Admin", description = "Manages Notification Admin operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class NotificationAdminController {

    private final NotificationDeliveryService deliveryService;

    public NotificationAdminController(NotificationDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @Operation(summary = "List own preferences")
    @GetMapping("/notifications/preferences")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.PreferenceResponse>> listOwnPreferences(
            @AuthenticationPrincipal Jwt jwt) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.listPreferences(UUID.fromString(jwt.getSubject()), type));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @Operation(summary = "Save own preference")
    @PutMapping("/notifications/preferences")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PreferenceResponse> saveOwnPreference(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.PreferenceRequest request) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.savePreference(UUID.fromString(jwt.getSubject()), type, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List templates")
    @GetMapping("/admin/notifications/templates")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.TemplateResponse>> listTemplates() {
        return ResponseEntity.ok(deliveryService.listTemplates());
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create template")
    @PostMapping("/admin/notifications/templates")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> createTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.TemplateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deliveryService.createTemplate(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get template")
    @GetMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> getTemplate(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getTemplate(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Update template")
    @PutMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> updateTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.TemplateRequest request) {
        return ResponseEntity.ok(deliveryService.updateTemplate(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set active")
    @PatchMapping("/admin/notifications/templates/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> setActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        String note = body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(deliveryService.setTemplateActive(actor(jwt), id, active, note));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @GetMapping("/admin/notifications/templates/{id}/versions")
    public ResponseEntity<List<Map<String, Object>>> versions(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateVersions(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Save recipient")
    @GetMapping("/admin/notifications/templates/{id}/audit")
    public ResponseEntity<List<Map<String, Object>>> templateAudit(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateAudit(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Save recipient")
    @PutMapping("/admin/notifications/recipients")
    public ResponseEntity<com.revocart.supportnotification.dto.response.AdminRecipientResponse> saveRecipient(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.AdminRecipientRequest request) {
        // An Admin configures their own operational recipient settings.
        UUID adminId = actor(jwt);
        return ResponseEntity.ok(deliveryService.saveAdminRecipient(adminId, adminId, request));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List recipients")
    @GetMapping("/admin/notifications/recipients")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.AdminRecipientResponse>> listRecipients(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(deliveryService.listAdminRecipients(actor(jwt)));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List logs")
    @GetMapping("/admin/notification-delivery-logs")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PageResponse<com.revocart.supportnotification.dto.response.DeliveryResponse>> listLogs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(deliveryService.listDeliveries(status, channel, category, userId, page, size));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get log")
    @GetMapping("/admin/notification-delivery-logs/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.DeliveryResponse> getLog(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDelivery(id));
    }

    @PreAuthorize("hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Retry")
    @PostMapping("/admin/notification-delivery-logs/{id}/retry")
    public ResponseEntity<com.revocart.supportnotification.dto.response.DeliveryResponse> retry(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.manualRetry(actor(jwt), id));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
