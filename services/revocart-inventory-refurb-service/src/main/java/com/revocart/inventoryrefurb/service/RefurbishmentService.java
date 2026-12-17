
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.CompleteRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceRefurbishmentRequest;
import com.revocart.inventoryrefurb.dto.response.RefurbishmentResponse;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import java.util.List;

public interface RefurbishmentService {

    // Existing inventory-unit refurbishment

    RefurbishmentResponse createRefurbishmentJob(
            CreateRefurbishmentRequest request
    );
    List<RefurbishmentResponse> getRefurbishmentsByUsedDeviceIntake(Long intakeId);
    RefurbishmentResponse cancelRefurbishment(
            Long jobId,
            String cancellationReason
    );
    // New used-device intake refurbishment
    RefurbishmentResponse retryFailedRefurbishment(Long jobId);
    RefurbishmentResponse createUsedDeviceRefurbishmentJob(
            CreateUsedDeviceRefurbishmentRequest request
    );

    RefurbishmentResponse startRefurbishment(Long jobId);

    RefurbishmentResponse completeRefurbishment(
            Long jobId,
            CompleteRefurbishmentRequest request
    );

    RefurbishmentResponse failRefurbishment(
            Long jobId,
            String failureReason
    );

    RefurbishmentResponse getRefurbishmentById(Long jobId);

    List<RefurbishmentResponse> getRefurbishmentsByStatus(
            RefurbishmentStatus status
    );

    List<RefurbishmentResponse> getRefurbishmentsByInventoryUnit(
            Long inventoryUnitId
    );
}
