package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Device details with related records.")
public record DeviceDetail(
        @Schema(description = "Device details.") DeviceResponse device,
        @Schema(description = "Quality checks.") List<QualityCheckResponse> qualityChecks,
        @Schema(description = "Refurbishment tasks.") List<RefurbishmentTaskResponse> refurbishmentTasks,
        @Schema(description = "Inventory movements.") List<MovementResponse> movements
) {
}
