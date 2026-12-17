package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.CreateInventoryReservationRequest;
import com.revocart.inventoryrefurb.dto.response.InventoryReservationResponse;
import com.revocart.inventoryrefurb.service.InventoryReservationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/reservations")
@Tag(
        name = "Inventory Reservation Management",
        description = "APIs for reserving, confirming, releasing and expiring product inventory reservations"
)
public class InventoryReservationController {

    private final InventoryReservationService reservationService;

    public InventoryReservationController(
            InventoryReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @Operation(
            summary = "Reserve inventory stock",
            description = "Reserves the requested quantity for an order after checking available inventory. Optionally accepts an expiry timestamp."
    )
    public ResponseEntity<InventoryReservationResponse> reserveStock(
            @Valid @RequestBody CreateInventoryReservationRequest request) {

        InventoryReservationResponse response =
                reservationService.reserveStock(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get reservation by ID",
            description = "Retrieves reservation details using the unique reservation ID."
    )
    public ResponseEntity<InventoryReservationResponse> getReservationById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reservationService.getReservationById(id)
        );
    }

    @GetMapping("/order/{orderId}")
    @Operation(
            summary = "Get reservations by order ID",
            description = "Retrieves all inventory reservations associated with the specified order."
    )
    public ResponseEntity<List<InventoryReservationResponse>>
    getReservationsByOrderId(@PathVariable Long orderId) {

        return ResponseEntity.ok(
                reservationService.getReservationsByOrderId(orderId)
        );
    }

    @PatchMapping("/{id}/confirm")
    @Operation(
            summary = "Confirm inventory reservation",
            description = "Confirms an active reservation and deducts its quantity from on-hand and reserved inventory."
    )
    public ResponseEntity<InventoryReservationResponse> confirmReservation(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reservationService.confirmReservation(id)
        );
    }

    @PatchMapping("/{id}/release")
    @Operation(
            summary = "Release inventory reservation",
            description = "Releases an active reservation and makes its reserved quantity available for other orders."
    )
    public ResponseEntity<InventoryReservationResponse> releaseReservation(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reservationService.releaseReservation(id)
        );
    }

    @PatchMapping("/{id}/expire")
    @Operation(
            summary = "Expire inventory reservation",
            description = "Expires an active reservation whose expiry timestamp has passed and releases its reserved quantity."
    )
    public ResponseEntity<InventoryReservationResponse> expireReservation(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reservationService.expireReservation(id)
        );
    }
}
