package com.revocart.reporting.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "One analytics section from an owning service.")
public record Section(
        @Schema(description = "Owning service name.")
        String service,
        @Schema(description = "Section key.")
        String section,
        @Schema(description = "True if the owning service returned data.")
        boolean available,
        @Schema(description = "Statistics returned by the owning service. Empty when unavailable.")
        Map<String, Object> data,
        @Schema(description = "HTTP status from the owning service when unavailable.")
        Integer httpStatus,
        @Schema(description = "Error message when unavailable.")
        String error) {
}
