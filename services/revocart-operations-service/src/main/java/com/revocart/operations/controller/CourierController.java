package com.revocart.operations.controller;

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

@RestController
public class CourierController {

    private final CourierService service;
    private final String webhookToken;

    public CourierController(CourierService service,
                             @Value("${revocart.shipping.webhook-token:}") String webhookToken) {
        this.service = service;
        this.webhookToken = webhookToken;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<List<CourierService.CourierProviderResponse>> listProviders() {
        return ResponseEntity.ok(service.listProviders());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/shipping/couriers")
    public ResponseEntity<CourierService.CourierProviderResponse> createProvider(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CourierService.CourierProviderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createProvider(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierService.CourierProviderResponse> getProvider(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProvider(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/shipping/couriers/{id}")
    public ResponseEntity<CourierService.CourierProviderResponse> updateProvider(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody CourierService.CourierProviderRequest request) {
        return ResponseEntity.ok(service.updateProvider(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/shipping/couriers/{id}/active")
    public ResponseEntity<CourierService.CourierProviderResponse> setProviderActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setProviderActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<List<CourierService.CourierRegionResponse>> listRegions(@PathVariable UUID id) {
        service.getProvider(id);
        return ResponseEntity.ok(service.listRegions(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/shipping/couriers/{id}/regions")
    public ResponseEntity<CourierService.CourierRegionResponse> addRegion(
            @PathVariable UUID id, @RequestBody CourierService.CourierRegionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addRegion(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/shipping/courier-regions")
    public ResponseEntity<List<CourierService.CourierRegionResponse>> listAllRegions() {
        return ResponseEntity.ok(service.listRegions(null));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/shipping/courier-regions/{regionId}/active")
    public ResponseEntity<CourierService.CourierRegionResponse> setRegionActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID regionId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setRegionActive(actor(jwt), regionId, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/shipping/couriers/select")
    public ResponseEntity<CourierService.CourierSelectionResponse> select(
            @RequestBody CourierService.CourierSelectionRequest request) {
        return ResponseEntity.ok(service.selectCourier(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<CourierService.TrackingEventResponse> recordTracking(
            @AuthenticationPrincipal Jwt jwt, @RequestBody CourierService.TrackingUpdateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordTracking(actor(jwt), request, "MANUAL"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/shipping/tracking")
    public ResponseEntity<List<CourierService.TrackingEventResponse>> trackingHistory(@RequestParam UUID shipmentId) {
        return ResponseEntity.ok(service.listTracking(shipmentId));
    }

    @PostMapping("/api/v1/webhooks/shipping/{providerCode}")
    public ResponseEntity<CourierService.TrackingEventResponse> providerWebhook(
            @PathVariable String providerCode,
            @RequestHeader(value = "X-Webhook-Token", required = false) String token,
            @RequestBody CourierService.TrackingUpdateRequest request) {
        if (webhookToken == null || webhookToken.isBlank() || token == null
                || !MessageDigest.isEqual(webhookToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WEBHOOK_UNAUTHORIZED", "Invalid shipping webhook token.");
        }
        CourierService.TrackingUpdateRequest normalized = new CourierService.TrackingUpdateRequest(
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
