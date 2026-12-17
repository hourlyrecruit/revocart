package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record CampaignResponse(UUID id, String name, String description, Instant startsAt, Instant endsAt,
                                   boolean active, UUID createdBy, Instant createdAt, Instant updatedAt) {
    }
