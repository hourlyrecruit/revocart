package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Attachment details.")
public record AttachmentResponse(
        @Schema(description = "Attachment ID.") UUID id,
        @Schema(description = "Attachment type.") String attachmentType,
        @Schema(description = "Original filename.") String originalFilename,
        @Schema(description = "Content type.") String contentType,
        @Schema(description = "File size in bytes.") long sizeBytes,
        @Schema(description = "Upload time.") Instant createdAt,
        @Schema(description = "Download URL.") String downloadUrl) {
}
