package com.revocart.reporting.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Exported report file.")
public record ExportFile(
        @Schema(description = "Suggested file name for the export.")
        String filename,
        @Schema(description = "MIME type of the exported file.")
        String contentType,
        @Schema(description = "Exported file content.")
        byte[] bytes) {
}
