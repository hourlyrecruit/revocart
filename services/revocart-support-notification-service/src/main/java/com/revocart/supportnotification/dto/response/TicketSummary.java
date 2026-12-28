package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Support ticket summary.")
public record TicketSummary(
        @Schema(description = "Support ticket ID.")
        UUID id,
        @Schema(description = "Human-readable ticket reference.")
        String ticketReference,
        @Schema(description = "Buyer user ID.")
        UUID userId,
        @Schema(description = "Ticket subject.")
        String subject,
        @Schema(description = "Ticket category.")
        String category,
        @Schema(description = "Ticket description.")
        String description,
        @Schema(description = "Current ticket status.")
        String status,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt,
        @Schema(description = "Resolve or close time, if resolved.")
        Instant resolvedAt) {
}
