package com.revocart.operations.dto.response;

import com.revocart.operations.storage.StorageVisibility;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Stored file details.")
public record StoredFile(
        @Schema(description = "Storage key.") String storageKey,
        @Schema(description = "Original filename.") String originalFilename,
        @Schema(description = "Content type.") String contentType,
        @Schema(description = "File size in bytes.") long sizeBytes,
        @Schema(description = "Storage visibility.") StorageVisibility visibility,
        @Schema(description = "Storage bucket.") String bucket) {
}
