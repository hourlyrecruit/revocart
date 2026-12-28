package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request with internal and customer notes.")
public record NotesRequest(
        @Schema(description = "Internal notes.") String internalNotes,
        @Schema(description = "Message shown to the customer.") String customerVisibleMessage) {
}
