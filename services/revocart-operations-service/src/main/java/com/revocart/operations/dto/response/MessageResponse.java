package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MessageResponse(UUID id, UUID authorId, String authorRole, String visibility,
                                  String message, Instant createdAt) {
    }
