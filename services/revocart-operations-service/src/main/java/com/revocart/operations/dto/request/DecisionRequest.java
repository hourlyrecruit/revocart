package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request with a decision note.")
public record DecisionRequest(
        @Schema(description = "Decision note.") String note) {
}
