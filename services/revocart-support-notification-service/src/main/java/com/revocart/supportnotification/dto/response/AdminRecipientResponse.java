package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Admin notification recipient setting.")
public record AdminRecipientResponse(
        @Schema(description = "Recipient setting ID.")
        UUID id,
        @Schema(description = "Admin user ID.")
        UUID adminId,
        @Schema(description = "Event category key.")
        String eventCategory,
        @Schema(description = "Notification email address.")
        String email,
        @Schema(description = "Notification mobile number.")
        String mobile,
        @Schema(description = "True when the recipient setting is active.")
        boolean active) {
}
