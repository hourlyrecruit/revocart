package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record TicketSummary(UUID id, String ticketReference, UUID userId, String subject, String category,
                            String description, String status, Instant createdAt, Instant updatedAt,
                            Instant resolvedAt) {
}
