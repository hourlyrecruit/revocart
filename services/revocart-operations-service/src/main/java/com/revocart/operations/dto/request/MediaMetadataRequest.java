package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Request to update media metadata.")
public record MediaMetadataRequest(
        @Schema(description = "Media title.") String title,
        @Schema(description = "Alternative text.") String altText,
        @Schema(description = "Media category.") String category,
        @Schema(description = "Additional metadata.") Map<String, Object> metadata) {
}
