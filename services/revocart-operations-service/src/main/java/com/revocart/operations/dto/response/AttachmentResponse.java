package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(UUID id, String attachmentType, String originalFilename,
                                     String contentType, long sizeBytes, Instant createdAt,
                                     String downloadUrl) {
    }
