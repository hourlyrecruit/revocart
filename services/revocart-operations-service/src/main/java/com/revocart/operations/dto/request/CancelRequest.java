package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to cancel a record.")
public record CancelRequest(
        @Schema(description = "Cancellation reason.") String reason) {
}
