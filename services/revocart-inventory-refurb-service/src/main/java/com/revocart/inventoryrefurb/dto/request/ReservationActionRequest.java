package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to perform an action on a reservation.")
public record ReservationActionRequest(
        @Schema(description = "Action reason.") String reason) {
}
