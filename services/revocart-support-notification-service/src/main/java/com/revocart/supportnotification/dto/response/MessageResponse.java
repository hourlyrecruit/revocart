package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Support ticket message.")
public record MessageResponse(
        @Schema(description = "Message ID.")
        UUID id,
        @Schema(description = "Author user ID.")
        UUID authorId,
        @Schema(description = "Author role, such as BUYER or ADMIN.")
        String authorRole,
        @Schema(description = "Message text.")
        String message,
        @Schema(description = "True if the message is internal.")
        boolean internal,
        @Schema(description = "Creation time.")
        Instant createdAt) {
}
