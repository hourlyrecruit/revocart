package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.core.io.Resource;

@Schema(description = "Downloadable media file.")
public record MediaDownload(
        @Schema(description = "Media content resource.") Resource resource,
        @Schema(description = "Content type.") String contentType,
        @Schema(description = "Filename.") String filename) {
}
