package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record BannerResponse(UUID id, String title, UUID imageMediaId, String imageUrl, String targetUrl,
                                 Instant startsAt, Instant endsAt, int displayOrder, boolean active,
                                 UUID createdBy, Instant createdAt, Instant updatedAt) {
    }
