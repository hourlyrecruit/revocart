
package com.revocart.inventoryrefurb.controller;
import com.revocart.inventoryrefurb.dto.request.InspectUsedDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.response.UsedDeviceIntakeResponse;
import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceIntakeRequest;

import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;
import com.revocart.inventoryrefurb.service.UsedDeviceIntakeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/used-intakes")
@Tag(
        name = "Used Device Intake Management",
        description = "APIs for receiving, inspecting and managing pre-owned devices"
)
public class UsedDeviceIntakeController {

    private final UsedDeviceIntakeService intakeService;

    public UsedDeviceIntakeController(
            UsedDeviceIntakeService intakeService) {
        this.intakeService = intakeService;
    }

    @PostMapping
    @Operation(
            summary = "Receive used device",
            description = "Registers a pre-owned device received from a customer, supplier or trade-in."
    )
    public ResponseEntity<UsedDeviceIntakeResponse> receiveUsedDevice(
            @Valid @RequestBody CreateUsedDeviceIntakeRequest request) {

        UsedDeviceIntakeResponse response =
                intakeService.receiveUsedDevice(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(
            summary = "Get all used device intakes",
            description = "Retrieves all registered used device intake records."
    )
    public ResponseEntity<List<UsedDeviceIntakeResponse>> getAllIntakes() {

        return ResponseEntity.ok(intakeService.getAllIntakes());
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get intake by ID",
            description = "Retrieves a used device intake record using its ID."
    )
    public ResponseEntity<UsedDeviceIntakeResponse> getIntakeById(
            @PathVariable Long id) {

        return ResponseEntity.ok(intakeService.getIntakeById(id));
    }

    @GetMapping("/product/{productId}")
    @Operation(
            summary = "Get intakes by product",
            description = "Retrieves used device intake records for a product."
    )
    public ResponseEntity<List<UsedDeviceIntakeResponse>> getIntakesByProduct(
            @PathVariable Long productId) {

        return ResponseEntity.ok(
                intakeService.getIntakesByProductId(productId)
        );
    }
    @PatchMapping("/{intakeId}/reinspect")
    @Operation(
            summary = "Reinspect a failed used device",
            description = "Reinspects a device whose refurbishment previously failed. "
                    + "The device can be approved again for refurbishment or rejected."
    )
    public ResponseEntity<UsedDeviceIntakeResponse> reinspectFailedDevice(
            @PathVariable Long intakeId,
            @Valid @RequestBody InspectUsedDeviceIntakeRequest request) {

        UsedDeviceIntakeResponse response =
                intakeService.reinspectFailedDevice(intakeId, request);

        return ResponseEntity.ok(response);
    }
    @GetMapping("/location/{locationId}")
    @Operation(
            summary = "Get intakes by location",
            description = "Retrieves used device intake records for a location."
    )
    public ResponseEntity<List<UsedDeviceIntakeResponse>> getIntakesByLocation(
            @PathVariable Long locationId) {

        return ResponseEntity.ok(
                intakeService.getIntakesByLocationId(locationId)
        );
    }

    @PatchMapping("/{id}/start-inspection")
    @Operation(
            summary = "Start used device inspection",
            description = "Changes the intake status from RECEIVED to UNDER_INSPECTION."
    )
    public ResponseEntity<UsedDeviceIntakeResponse> startInspection(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                intakeService.startInspection(id)
        );
    }

    @GetMapping("/status/{status}")
    @Operation(
            summary = "Get intakes by status",
            description = "Filters used device intake records by lifecycle status."
    )
    public ResponseEntity<List<UsedDeviceIntakeResponse>> getIntakesByStatus(
            @PathVariable UsedDeviceIntakeStatus status) {

        return ResponseEntity.ok(
                intakeService.getIntakesByStatus(status)
        );
    }

    @GetMapping("/source/{sourceType}")
    @Operation(
            summary = "Get intakes by source",
            description = "Filters used device intake records by source type."
    )
    public ResponseEntity<List<UsedDeviceIntakeResponse>> getIntakesBySourceType(
            @PathVariable UsedDeviceSourceType sourceType) {

        return ResponseEntity.ok(
                intakeService.getIntakesBySourceType(sourceType)
        );
    }

    @PatchMapping("/{id}/inspect")
    @Operation(
            summary = "Inspect used device",
            description = "Records the inspection condition and approves or rejects the used device."
    )
    public ResponseEntity<UsedDeviceIntakeResponse> inspectUsedDevice(
            @PathVariable Long id,
            @Valid @RequestBody InspectUsedDeviceIntakeRequest request) {

        return ResponseEntity.ok(
                intakeService.inspectUsedDevice(id, request)
        );
    }

}
