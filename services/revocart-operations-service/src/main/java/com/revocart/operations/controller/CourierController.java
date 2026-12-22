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
import com.revocart.operations.service.CourierService;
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

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List providers")
    @GetMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<List<CourierProviderResponse>> listProviders() {
        return ResponseEntity.ok(service.listProviders());
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create provider")
    @PostMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<CourierProviderResponse> createProvider(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CourierProviderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createProvider(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get provider")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierProviderResponse> getProvider(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProvider(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update provider")
    @PutMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierProviderResponse> updateProvider(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody CourierProviderRequest request) {
        return ResponseEntity.ok(service.updateProvider(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set provider active")
    @PatchMapping("/api/v1/admin/shipping/couriers/{id}/active")
    public ResponseEntity<CourierProviderResponse> setProviderActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setProviderActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List regions")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<List<CourierRegionResponse>> listRegions(@PathVariable UUID id) {
        service.getProvider(id);
        return ResponseEntity.ok(service.listRegions(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Add region")
    @PostMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<CourierRegionResponse> addRegion(
            @PathVariable UUID id, @RequestBody CourierRegionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addRegion(id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List all regions")
    @GetMapping("/api/v1/admin/shipping/courier-regions")
    public ResponseEntity<List<CourierRegionResponse>> listAllRegions() {
        return ResponseEntity.ok(service.listRegions(null));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set region active")
    @PatchMapping("/api/v1/admin/shipping/courier-regions/{regionId}/active")
    public ResponseEntity<CourierRegionResponse> setRegionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID regionId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setRegionActive(actor(jwt), regionId, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Select")
    @PostMapping("/api/v1/admin/shipping/couriers/select")
    public ResponseEntity<CourierSelectionResponse> select(
            @RequestBody CourierSelectionRequest request) {
        return ResponseEntity.ok(service.selectCourier(request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record tracking")
    @PostMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<TrackingEventResponse> recordTracking(
            @AuthenticationPrincipal Jwt jwt, @RequestBody TrackingUpdateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordTracking(actor(jwt), request, "MANUAL"));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Tracking history")
    @GetMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<List<TrackingEventResponse>> trackingHistory(@RequestParam UUID shipmentId) {
        return ResponseEntity.ok(service.listTracking(shipmentId));
    }

    @Operation(summary = "Provider webhook")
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
