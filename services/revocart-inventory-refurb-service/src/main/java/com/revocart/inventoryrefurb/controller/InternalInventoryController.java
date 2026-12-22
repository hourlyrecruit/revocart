package com.revocart.inventoryrefurb.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.inventoryrefurb.dto.request.AcquiredDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationActionRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationRequest;
import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.exception.ApiException;
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStockService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@Tag(name = "02 - Internal Inventory", description = "Manages Internal Inventory operations for this service.")
@RestController
@RequestMapping("/internal/v1/inventory")
public class InternalInventoryController {

    private final InventoryService inventoryService;
    private final InventoryStockService inventoryStockService;
    private final String internalToken;

    public InternalInventoryController(InventoryService inventoryService,
                                       InventoryStockService inventoryStockService,
                                       @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.inventoryService = inventoryService;
        this.inventoryStockService = inventoryStockService;
        this.internalToken = internalToken;
    }

    @Operation(summary = "Stats")
    @GetMapping("/stats")
    public ResponseEntity<InventoryStatsResponse> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(inventoryService.stats());
    }

    @Operation(summary = "Availability")
    @GetMapping("/availability/{catalogProductId}")
    public ResponseEntity<AvailabilityResponse> availability(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID catalogProductId,
            @RequestParam(required = false) UUID storeId) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.availability(catalogProductId, storeId));
    }

    @Operation(summary = "Stock")
    @GetMapping("/stock")
    public ResponseEntity<List<StockItemResponse>> stock(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam(required = false) UUID catalogProductId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID storeId) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.listStock(catalogProductId, warehouseId, storeId));
    }

    @Operation(summary = "Reserve")
    @PostMapping("/reservations")
    public ResponseEntity<ReservationResponse> reserve(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody ReservationRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryStockService.reserve(request));
    }

    @Operation(summary = "Get reservation")
    @GetMapping("/reservations/{reservationReference}")
    public ResponseEntity<ReservationResponse> getReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.getReservation(reservationReference));
    }

    @Operation(summary = "Release reservation")
    @PostMapping("/reservations/{reservationReference}/release")
    public ResponseEntity<ReservationResponse> releaseReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference,
            @RequestBody(required = false) ReservationActionRequest request) {
        verify(token);
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(inventoryStockService.releaseReservation(
                reservationReference, reason, null));
    }

    @Operation(summary = "Commit reservation")
    @PostMapping("/reservations/{reservationReference}/commit")
    public ResponseEntity<ReservationResponse> commitReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference,
            @RequestBody(required = false) ReservationActionRequest request) {
        verify(token);
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(inventoryStockService.commitReservation(
                reservationReference, reason, null));
    }

    @Operation(summary = "Create supplier stock")
    @PostMapping("/supplier-stock")
    public ResponseEntity<com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse> createSupplierStock(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody com.revocart.inventoryrefurb.dto.request.SupplierStockRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.createSupplierStock(null, request));
    }

    @Operation(summary = "Intake acquired device")
    @PostMapping("/acquired-devices")
    public ResponseEntity<DeviceDetail> intakeAcquiredDevice(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody AcquiredDeviceIntakeRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.intakeAcquiredDeviceInternal(request));
    }

    @Operation(summary = "Get acquired device")
    @GetMapping("/acquired-devices/{sellingRequestId}")
    public ResponseEntity<DeviceDetail> getAcquiredDevice(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID sellingRequestId) {
        verify(token);
        return ResponseEntity.ok(inventoryService.getBySellingRequestIdInternal(sellingRequestId));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
