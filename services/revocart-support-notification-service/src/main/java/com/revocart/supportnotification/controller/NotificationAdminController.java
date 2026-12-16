package com.revocart.supportnotification.controller;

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

@RestController
@RequestMapping("/api/v1")
public class NotificationAdminController {

    private final NotificationDeliveryService deliveryService;

    public NotificationAdminController(NotificationDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @GetMapping("/notifications/preferences")
    public ResponseEntity<List<NotificationDeliveryService.PreferenceResponse>> listOwnPreferences(
            @AuthenticationPrincipal Jwt jwt) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.listPreferences(UUID.fromString(jwt.getSubject()), type));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @PutMapping("/notifications/preferences")
    public ResponseEntity<NotificationDeliveryService.PreferenceResponse> saveOwnPreference(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody NotificationDeliveryService.PreferenceRequest request) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.savePreference(UUID.fromString(jwt.getSubject()), type, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notifications/templates")
    public ResponseEntity<List<NotificationDeliveryService.TemplateResponse>> listTemplates() {
        return ResponseEntity.ok(deliveryService.listTemplates());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/notifications/templates")
    public ResponseEntity<NotificationDeliveryService.TemplateResponse> createTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody NotificationDeliveryService.TemplateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deliveryService.createTemplate(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<NotificationDeliveryService.TemplateResponse> getTemplate(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getTemplate(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<NotificationDeliveryService.TemplateResponse> updateTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody NotificationDeliveryService.TemplateRequest request) {
        return ResponseEntity.ok(deliveryService.updateTemplate(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/notifications/templates/{id}/active")
    public ResponseEntity<NotificationDeliveryService.TemplateResponse> setActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        String note = body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(deliveryService.setTemplateActive(actor(jwt), id, active, note));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notifications/templates/{id}/versions")
    public ResponseEntity<List<Map<String, Object>>> versions(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateVersions(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notifications/templates/{id}/audit")
    public ResponseEntity<List<Map<String, Object>>> templateAudit(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateAudit(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/notifications/recipients")
    public ResponseEntity<NotificationDeliveryService.AdminRecipientResponse> saveRecipient(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody NotificationDeliveryService.AdminRecipientRequest request) {
        // An Admin configures their own operational recipient settings.
        UUID adminId = actor(jwt);
        return ResponseEntity.ok(deliveryService.saveAdminRecipient(adminId, adminId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notifications/recipients")
    public ResponseEntity<List<NotificationDeliveryService.AdminRecipientResponse>> listRecipients(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(deliveryService.listAdminRecipients(actor(jwt)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notification-delivery-logs")
    public ResponseEntity<NotificationDeliveryService.PageResponse<NotificationDeliveryService.DeliveryResponse>> listLogs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(deliveryService.listDeliveries(status, channel, category, userId, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/notification-delivery-logs/{id}")
    public ResponseEntity<NotificationDeliveryService.DeliveryResponse> getLog(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDelivery(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/notification-delivery-logs/{id}/retry")
    public ResponseEntity<NotificationDeliveryService.DeliveryResponse> retry(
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
