package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MessageResponse(UUID id, UUID authorId, String authorRole, String message, boolean internal,
                              Instant createdAt) {
}
