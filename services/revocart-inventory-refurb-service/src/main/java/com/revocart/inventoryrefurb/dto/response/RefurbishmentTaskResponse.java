package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Refurbishment task details.")
public record RefurbishmentTaskResponse(
        @Schema(description = "Task ID.") UUID id,
        @Schema(description = "Task type.") String taskType,
        @Schema(description = "Task status.") String status,
        @Schema(description = "Assigned user ID.") UUID assignedTo,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Start time, if started.") Instant startedAt,
        @Schema(description = "Completion time, if completed.") Instant completedAt,
        @Schema(description = "User ID that completed the task.") UUID completedBy
) {
}
