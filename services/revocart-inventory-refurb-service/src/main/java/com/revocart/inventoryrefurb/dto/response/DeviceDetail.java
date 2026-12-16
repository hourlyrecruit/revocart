package com.revocart.inventoryrefurb.dto.response;

import java.util.List;

public record DeviceDetail(
        DeviceResponse device,
        List<QualityCheckResponse> qualityChecks,
        List<RefurbishmentTaskResponse> refurbishmentTasks,
        List<MovementResponse> movements
) {
}
