package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to add a message.")
public record MessageRequest(
        @Schema(description = "Message text.") String message,
        @Schema(description = "Message visibility.") String visibility) {
}
