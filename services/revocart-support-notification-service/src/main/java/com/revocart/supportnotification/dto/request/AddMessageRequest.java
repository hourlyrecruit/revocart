package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to add a message to a support ticket.")
public record AddMessageRequest(
        @Schema(description = "Message text. It must not be blank.")
        String message,
        @Schema(description = "True to mark the message as internal. Used only by staff endpoints.")
        Boolean internal) {
}
