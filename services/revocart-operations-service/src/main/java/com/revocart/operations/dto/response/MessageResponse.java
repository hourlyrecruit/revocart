package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Message details.")
public record MessageResponse(
        @Schema(description = "Message ID.") UUID id,
        @Schema(description = "Author user ID.") UUID authorId,
        @Schema(description = "Author role.") String authorRole,
        @Schema(description = "Message visibility.") String visibility,
        @Schema(description = "Message text.") String message,
        @Schema(description = "Creation time.") Instant createdAt) {
}
