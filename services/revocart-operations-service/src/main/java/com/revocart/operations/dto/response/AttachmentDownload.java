package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.core.io.Resource;

@Schema(description = "Downloadable attachment.")
public record AttachmentDownload(
        @Schema(description = "Attachment content resource.") Resource resource,
        @Schema(description = "Original filename.") String originalFilename,
        @Schema(description = "Content type.") String contentType) {
}
