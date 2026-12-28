package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create a support ticket.")
public record CreateTicketRequest(
        @Schema(description = "Support ticket subject.")
        String subject,
        @Schema(description = "Support ticket category.")
        String category,
        @Schema(description = "Detailed description of the problem.")
        String description) {
}
