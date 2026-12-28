package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Audit log entry.")
public record AuditEntry(
        @Schema(description = "Audit entry ID.") UUID id,
        @Schema(description = "Audit action.") String action,
        @Schema(description = "User ID that performed the action.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Audit details.") String details,
        @Schema(description = "Event time.") Instant createdAt) {
}
