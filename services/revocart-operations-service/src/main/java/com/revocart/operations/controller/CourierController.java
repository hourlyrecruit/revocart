package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.CourierProviderRequest;
import com.revocart.operations.dto.request.CourierRegionRequest;
import com.revocart.operations.dto.request.CourierSelectionRequest;
import com.revocart.operations.dto.request.TrackingUpdateRequest;
import com.revocart.operations.dto.response.CourierProviderResponse;
import com.revocart.operations.dto.response.CourierRegionResponse;
import com.revocart.operations.dto.response.CourierSelectionResponse;
import com.revocart.operations.dto.response.TrackingEventResponse;

import com.revocart.operations.exception.ApiException;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.CourierService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "05 - Courier", description = "Manages Courier operations for this service.")
@RestController
public class CourierController {

    private final CourierService service;
    private final String webhookToken;

    public CourierController(CourierService service,
                             @Value("${revocart.shipping.webhook-token:}") String webhookToken) {
        this.service = service;
        this.webhookToken = webhookToken;
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier providers returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CourierProviderResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List providers", description = "PURPOSE: Lists courier providers. WHAT: Returns configured providers. WHEN: When managing shipping. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<List<CourierProviderResponse>> listProviders() {
        return ResponseEntity.ok(service.listProviders());
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Courier provider created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierProviderResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create provider", description = "PURPOSE: Creates a courier provider. WHAT: Validates and stores the provider. WHEN: When adding a courier. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<CourierProviderResponse> createProvider(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CourierProviderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createProvider(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier provider returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierProviderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Courier provider not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get provider", description = "PURPOSE: Gets one courier provider. WHAT: Loads the provider by ID. WHEN: When viewing a courier. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierProviderResponse> getProvider(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProvider(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier provider updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierProviderResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Courier provider not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update provider", description = "PURPOSE: Updates a courier provider. WHAT: Validates and saves the provider. WHEN: When editing a courier. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierProviderResponse> updateProvider(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody CourierProviderRequest request) {
        return ResponseEntity.ok(service.updateProvider(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier provider active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierProviderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Courier provider not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set provider active", description = "PURPOSE: Activates or deactivates a provider. WHAT: Updates the active flag. WHEN: When enabling or disabling a courier. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/shipping/couriers/{id}/active")
    public ResponseEntity<CourierProviderResponse> setProviderActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setProviderActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier regions returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CourierRegionResponse.class)))),
            @ApiResponse(responseCode = "404", description = "Courier provider not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List regions", description = "PURPOSE: Lists regions for a provider. WHAT: Returns provider regions. WHEN: When configuring service areas. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<List<CourierRegionResponse>> listRegions(@PathVariable UUID id) {
        service.getProvider(id);
        return ResponseEntity.ok(service.listRegions(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Courier region added.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierRegionResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Courier provider not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Add region", description = "PURPOSE: Adds a courier region. WHAT: Stores the region for a provider. WHEN: When adding a service area. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<CourierRegionResponse> addRegion(
            @PathVariable UUID id, @RequestBody CourierRegionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addRegion(id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier regions returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CourierRegionResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List all regions", description = "PURPOSE: Lists all courier regions. WHAT: Returns regions for all providers. WHEN: When reviewing coverage. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/shipping/courier-regions")
    public ResponseEntity<List<CourierRegionResponse>> listAllRegions() {
        return ResponseEntity.ok(service.listRegions(null));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier region active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierRegionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Courier region not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set region active", description = "PURPOSE: Activates or deactivates a region. WHAT: Updates the active flag. WHEN: When enabling or disabling an area. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/shipping/courier-regions/{regionId}/active")
    public ResponseEntity<CourierRegionResponse> setRegionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID regionId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setRegionActive(actor(jwt), regionId, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Courier selected.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CourierSelectionResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Select", description = "PURPOSE: Selects a courier for a shipment. WHAT: Chooses the best provider. WHEN: When arranging shipment. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/shipping/couriers/select")
    public ResponseEntity<CourierSelectionResponse> select(
            @RequestBody CourierSelectionRequest request) {
        return ResponseEntity.ok(service.selectCourier(request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Tracking event recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = TrackingEventResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record tracking", description = "PURPOSE: Records a shipment tracking event. WHAT: Stores a manual tracking update. WHEN: When tracking information changes. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<TrackingEventResponse> recordTracking(
            @AuthenticationPrincipal Jwt jwt, @RequestBody TrackingUpdateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordTracking(actor(jwt), request, "MANUAL"));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tracking history returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = TrackingEventResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Tracking history", description = "PURPOSE: Gets shipment tracking history. WHAT: Returns tracking events for a shipment. WHEN: When reviewing shipment status. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<List<TrackingEventResponse>> trackingHistory(@RequestParam UUID shipmentId) {
        return ResponseEntity.ok(service.listTracking(shipmentId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Webhook tracking event recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = TrackingEventResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "WEBHOOK_UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Provider webhook", description = "PURPOSE: Receives courier tracking updates. WHAT: Validates X-Webhook-Token and stores the event. WHEN: When a courier sends a webhook. AUTHORIZATION: Public endpoint protected by X-Webhook-Token.")
    @PostMapping("/api/v1/webhooks/shipping/{providerCode}")
    public ResponseEntity<TrackingEventResponse> providerWebhook(
            @PathVariable String providerCode,
            @RequestHeader(value = "X-Webhook-Token", required = false) String token,
            @RequestBody TrackingUpdateRequest request) {
        if (webhookToken == null || webhookToken.isBlank() || token == null
                || !MessageDigest.isEqual(webhookToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WEBHOOK_UNAUTHORIZED", "Invalid shipping webhook token.");
        }
        TrackingUpdateRequest normalized = new TrackingUpdateRequest(
                request.shipmentId(), providerCode, request.trackingNumber(), request.status(),
                request.location(), request.remarks(), request.eventTime());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordTracking(null, normalized, "WEBHOOK"));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
