package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Media details.")
public record MediaResponse(
        @Schema(description = "Media ID.") UUID id,
        @Schema(description = "Storage key.") String storageKey,
        @Schema(description = "Original filename.") String originalFilename,
        @Schema(description = "Content type.") String contentType,
        @Schema(description = "File size in bytes.") long sizeBytes,
        @Schema(description = "Media title.") String title,
        @Schema(description = "Alternative text.") String altText,
        @Schema(description = "Media category.") String category,
        @Schema(description = "Media visibility.") String visibility,
        @Schema(description = "Additional metadata as JSON.") String metadata,
        @Schema(description = "True when the media is active.") boolean active,
        @Schema(description = "User ID that uploaded the media.") UUID uploadedBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Number of references to the media.") int referenceCount,
        @Schema(description = "Content URL.") String contentUrl) {
}
