package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a support ticket status.")
public record UpdateStatusRequest(
        @Schema(description = "New ticket status: OPEN, IN_PROGRESS, RESOLVED or CLOSED.")
        String status,
        @Schema(description = "Optional note. Staff note is stored as an admin message.")
        String note) {
}
