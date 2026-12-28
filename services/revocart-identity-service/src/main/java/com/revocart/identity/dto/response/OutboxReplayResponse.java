package com.revocart.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Outbox event replay result.")
public record OutboxReplayResponse(
        @Schema(description = "Outbox event ID.") UUID eventId,
        @Schema(description = "Status before the replay.") String previousStatus,
        @Schema(description = "Status after the replay.") String newStatus,
        @Schema(description = "Replay outcome.") String outcome,
        @Schema(description = "Replay time.") Instant replayedAt
) {
}
