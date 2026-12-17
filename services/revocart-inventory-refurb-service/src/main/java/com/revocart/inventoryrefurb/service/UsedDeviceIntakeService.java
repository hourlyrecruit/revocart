
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.CreateUsedDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.InspectUsedDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.response.UsedDeviceIntakeResponse;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;

import java.util.List;

public interface UsedDeviceIntakeService {

    UsedDeviceIntakeResponse receiveUsedDevice(
            CreateUsedDeviceIntakeRequest request
    );
    UsedDeviceIntakeResponse startInspection(Long intakeId);
    UsedDeviceIntakeResponse getIntakeById(Long intakeId);

    List<UsedDeviceIntakeResponse> getAllIntakes();

    List<UsedDeviceIntakeResponse> getIntakesByProductId(Long productId);

    List<UsedDeviceIntakeResponse> getIntakesByLocationId(Long locationId);

    List<UsedDeviceIntakeResponse> getIntakesByStatus(
            UsedDeviceIntakeStatus status
    );
    UsedDeviceIntakeResponse reinspectFailedDevice(
            Long intakeId,
            InspectUsedDeviceIntakeRequest request);

    List<UsedDeviceIntakeResponse> getIntakesBySourceType(
            UsedDeviceSourceType sourceType
    );

    UsedDeviceIntakeResponse inspectUsedDevice(
            Long intakeId,
            InspectUsedDeviceIntakeRequest request
    );
}
