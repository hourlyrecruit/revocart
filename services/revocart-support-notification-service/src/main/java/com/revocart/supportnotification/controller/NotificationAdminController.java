package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.exception.ErrorResponse;
import com.revocart.supportnotification.service.NotificationDeliveryService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1")
public class NotificationAdminController {

    private final NotificationDeliveryService deliveryService;

    public NotificationAdminController(NotificationDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Preferences returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PreferenceResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs the ADMIN or BUYER role.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @Operation(summary = "List own preferences", description = "PURPOSE: Lists the caller's notification preferences. WHAT: Returns preferences for the caller's role type. WHEN: When a user reviews notification settings. AUTHORIZATION: Bearer token with the ADMIN or BUYER role.")
    @GetMapping("/notifications/preferences")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.PreferenceResponse>> listOwnPreferences(
            @AuthenticationPrincipal Jwt jwt) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.listPreferences(UUID.fromString(jwt.getSubject()), type));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Preference saved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.PreferenceResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_CHANNEL.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs the ADMIN or BUYER role.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'BUYER')")
    @Operation(summary = "Save own preference", description = "PURPOSE: Saves a notification preference for the caller. WHAT: Validates and stores the preference. WHEN: When a user changes notification settings. AUTHORIZATION: Bearer token with the ADMIN or BUYER role.")
    @PutMapping("/notifications/preferences")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PreferenceResponse> saveOwnPreference(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.PreferenceRequest request) {
        String type = jwt.getClaimAsString("role") != null && jwt.getClaimAsString("role").contains("ADMIN")
                ? "ADMIN" : "BUYER";
        return ResponseEntity.ok(deliveryService.savePreference(UUID.fromString(jwt.getSubject()), type, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Templates returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TemplateResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List templates", description = "PURPOSE: Lists notification templates. WHAT: Returns all templates. WHEN: When staff reviews notification templates. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notifications/templates")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.TemplateResponse>> listTemplates() {
        return ResponseEntity.ok(deliveryService.listTemplates());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Template created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TemplateResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_CHANNEL.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "TEMPLATE_EXISTS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create template", description = "PURPOSE: Creates a notification template. WHAT: Validates and stores the template. WHEN: When staff adds a template. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/admin/notifications/templates")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> createTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.TemplateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deliveryService.createTemplate(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Template returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TemplateResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TEMPLATE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get template", description = "PURPOSE: Gets one notification template. WHAT: Loads the template by ID. WHEN: When staff views a template. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> getTemplate(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getTemplate(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Template updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TemplateResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_CHANNEL.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TEMPLATE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Update template", description = "PURPOSE: Updates a notification template. WHAT: Validates and saves the new template version. WHEN: When staff edits a template. AUTHORIZATION: Bearer token with a support authority.")
    @PutMapping("/admin/notifications/templates/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> updateTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.TemplateRequest request) {
        return ResponseEntity.ok(deliveryService.updateTemplate(actor(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Template active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TemplateResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TEMPLATE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set active", description = "PURPOSE: Activates or deactivates a template. WHAT: Updates the active flag and optional note. WHEN: When staff enables or disables a template. AUTHORIZATION: Bearer token with a support authority.")
    @PatchMapping("/admin/notifications/templates/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TemplateResponse> setActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        String note = body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(deliveryService.setTemplateActive(actor(jwt), id, active, note));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Template versions returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(type = "object")))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TEMPLATE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List template versions", description = "PURPOSE: Lists template versions. WHAT: Returns the version history for a template. WHEN: When staff reviews template changes. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notifications/templates/{id}/versions")
    public ResponseEntity<List<Map<String, Object>>> versions(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateVersions(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Template audit returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(type = "object")))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TEMPLATE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Template audit", description = "PURPOSE: Gets the template audit trail. WHAT: Returns template audit entries. WHEN: When staff audits template changes. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notifications/templates/{id}/audit")
    public ResponseEntity<List<Map<String, Object>>> templateAudit(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.listTemplateAudit(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recipient saved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.AdminRecipientResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Save recipient", description = "PURPOSE: Saves the caller's admin recipient settings. WHAT: Validates and stores the recipient settings. WHEN: When an admin changes notification recipients. AUTHORIZATION: Bearer token with a support authority.")
    @PutMapping("/admin/notifications/recipients")
    public ResponseEntity<com.revocart.supportnotification.dto.response.AdminRecipientResponse> saveRecipient(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.AdminRecipientRequest request) {
        // An Admin configures their own operational recipient settings.
        UUID adminId = actor(jwt);
        return ResponseEntity.ok(deliveryService.saveAdminRecipient(adminId, adminId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recipients returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.AdminRecipientResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List recipients", description = "PURPOSE: Lists the caller's admin notification recipients. WHAT: Returns recipient settings for the caller. WHEN: When an admin reviews operational recipients. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notifications/recipients")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.AdminRecipientResponse>> listRecipients(
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(deliveryService.listAdminRecipients(actor(jwt)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Delivery logs returned."),
            @ApiResponse(responseCode = "400", description = "INVALID_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List logs", description = "PURPOSE: Lists notification delivery logs. WHAT: Filters by status, channel, category, and user. WHEN: When staff reviews delivery results. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping(value = "/admin/notification-delivery-logs", produces = "application/json")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PageResponse<com.revocart.supportnotification.dto.response.DeliveryResponse>> listLogs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(deliveryService.listDeliveries(status, channel, category, userId, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Delivery log returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.DeliveryResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "DELIVERY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get log", description = "PURPOSE: Gets one delivery log. WHAT: Loads delivery details by ID. WHEN: When staff checks a delivery result. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/admin/notification-delivery-logs/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.DeliveryResponse> getLog(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDelivery(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Delivery retried.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.DeliveryResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "DELIVERY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "DELIVERY_ALREADY_SENT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Retry", description = "PURPOSE: Retries a failed notification delivery. WHAT: Starts a manual retry for the delivery. WHEN: When staff retries a failed notification. AUTHORIZATION: Bearer token with a support authority.")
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
