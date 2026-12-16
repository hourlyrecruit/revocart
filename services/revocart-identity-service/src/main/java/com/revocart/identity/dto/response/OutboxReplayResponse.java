package com.revocart.identity.dto.response;

import java.time.Instant;
import java.util.UUID;

public record OutboxReplayResponse(
        UUID eventId,
        String previousStatus,
        String newStatus,
        String outcome,
        Instant replayedAt
) {
}