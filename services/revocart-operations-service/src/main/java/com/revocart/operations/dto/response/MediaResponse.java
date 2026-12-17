package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MediaResponse(UUID id, String storageKey, String originalFilename, String contentType,
                                long sizeBytes, String title, String altText, String category, String visibility,
                                String metadata, boolean active, UUID uploadedBy, Instant createdAt,
                                Instant updatedAt, int referenceCount, String contentUrl) {
    }
