package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to replay an outbox event.")
public record OutboxReplayRequest(
        @Schema(description = "Reason for the replay.") String reason) {
}
