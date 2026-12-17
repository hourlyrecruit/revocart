
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.CompleteRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.response.RefurbishmentResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.service.RefurbishmentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/refurbishments")
@Tag(
        name = "Refurbishment Management",
        description = "APIs for inventory refurbishment and used-device refurbishment"
)
public class RefurbishmentController {

    private final RefurbishmentService refurbishmentService;

    public RefurbishmentController(
            RefurbishmentService refurbishmentService) {
        this.refurbishmentService = refurbishmentService;
    }

    // =========================================================
    // CREATE REFURBISHMENT JOB FOR EXISTING INVENTORY UNIT
    // =========================================================

    @PostMapping
    @Operation(
            summary = "Create inventory refurbishment job",
            description = "Creates a refurbishment job for an existing available inventory unit."
    )
    public ResponseEntity<RefurbishmentResponse> createRefurbishmentJob(
            @Valid @RequestBody CreateRefurbishmentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(refurbishmentService.createRefurbishmentJob(request));
    }

    // =========================================================
    // CREATE REFURBISHMENT JOB FROM USED DEVICE INTAKE
    // =========================================================

    @PostMapping("/used-device")
    @Operation(
            summary = "Create used-device refurbishment job",
            description = "Creates a refurbishment job for an approved used-device intake record."
    )
    public ResponseEntity<RefurbishmentResponse> createUsedDeviceRefurbishmentJob(
            @Valid @RequestBody CreateUsedDeviceRefurbishmentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        refurbishmentService
                                .createUsedDeviceRefurbishmentJob(request)
                );
    }

    // =========================================================
    // START REFURBISHMENT
    // =========================================================

    @PatchMapping("/{jobId}/start")
    @Operation(
            summary = "Start refurbishment",
            description = "Starts a pending inventory or used-device refurbishment job."
    )
    public ResponseEntity<RefurbishmentResponse> startRefurbishment(
            @PathVariable Long jobId) {

        return ResponseEntity.ok(
                refurbishmentService.startRefurbishment(jobId)
        );
    }

    // =========================================================
    // COMPLETE REFURBISHMENT
    // =========================================================

    @PatchMapping("/{jobId}/complete")
    @Operation(
            summary = "Complete refurbishment",
            description = "Completes refurbishment after quality-control validation."
    )
    public ResponseEntity<RefurbishmentResponse> completeRefurbishment(
            @PathVariable Long jobId,
            @Valid @RequestBody CompleteRefurbishmentRequest request) {

        return ResponseEntity.ok(
                refurbishmentService.completeRefurbishment(jobId, request)
        );
    }

    // =========================================================
    // FAIL REFURBISHMENT
    // =========================================================

    @PatchMapping("/{jobId}/fail")
    @Operation(
            summary = "Fail refurbishment",
            description = "Marks an in-progress refurbishment job as failed."
    )
    public ResponseEntity<RefurbishmentResponse> failRefurbishment(
            @PathVariable Long jobId,
            @RequestParam String failureReason) {

        return ResponseEntity.ok(
                refurbishmentService.failRefurbishment(
                        jobId,
                        failureReason
                )
        );
    }

    // =========================================================
    // GET REFURBISHMENT BY ID
    // =========================================================

    @GetMapping("/{jobId}")
    @Operation(
            summary = "Get refurbishment job",
            description = "Retrieves a refurbishment job by its ID."
    )
    public ResponseEntity<RefurbishmentResponse> getRefurbishmentById(
            @PathVariable Long jobId) {

        return ResponseEntity.ok(
                refurbishmentService.getRefurbishmentById(jobId)
        );
    }

    // =========================================================
    // GET REFURBISHMENTS BY STATUS
    // =========================================================

    @GetMapping("/status/{status}")
    @Operation(
            summary = "Get refurbishment jobs by status",
            description = "Retrieves refurbishment jobs filtered by status."
    )
    public ResponseEntity<List<RefurbishmentResponse>> getByStatus(
            @PathVariable RefurbishmentStatus status) {

        return ResponseEntity.ok(
                refurbishmentService.getRefurbishmentsByStatus(status)
        );
    }

    // =========================================================
    // GET REFURBISHMENTS BY INVENTORY UNIT
    // =========================================================

    @GetMapping("/unit/{inventoryUnitId}")
    @Operation(
            summary = "Get refurbishment history by inventory unit",
            description = "Retrieves refurbishment history for an inventory unit."
    )
    public ResponseEntity<List<RefurbishmentResponse>> getByInventoryUnit(
            @PathVariable Long inventoryUnitId) {

        return ResponseEntity.ok(
                refurbishmentService
                        .getRefurbishmentsByInventoryUnit(inventoryUnitId)
        );
    }
    @GetMapping("/used-device/{intakeId}")
    @Operation(
            summary = "Get refurbishment history by used device intake ID",
            description = "Retrieves all refurbishment jobs associated with a used device intake."
    )
    public ResponseEntity<List<RefurbishmentResponse>> getRefurbishmentsByUsedDeviceIntake(
            @PathVariable Long intakeId) {

        return ResponseEntity.ok(
                refurbishmentService.getRefurbishmentsByUsedDeviceIntake(intakeId)
        );
    }

    @PatchMapping("/{jobId}/retry")
    @Operation(
            summary = "Retry failed refurbishment",
            description = "Creates a new refurbishment attempt for a failed used-device job "
                    + "after the device has been reinspected and approved."
    )
    public ResponseEntity<RefurbishmentResponse> retryFailedRefurbishment(
            @PathVariable Long jobId) {

        RefurbishmentResponse response =
                refurbishmentService.retryFailedRefurbishment(jobId);

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{jobId}/cancel")
    @Operation(
            summary = "Cancel refurbishment",
            description = "Cancels a pending or in-progress refurbishment job "
                    + "and records the cancellation reason."
    )
    public ResponseEntity<RefurbishmentResponse> cancelRefurbishment(
            @PathVariable Long jobId,
            @RequestParam String cancellationReason) {

        return ResponseEntity.ok(
                refurbishmentService.cancelRefurbishment(
                        jobId,
                        cancellationReason
                )
        );
    }

}
