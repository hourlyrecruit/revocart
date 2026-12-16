package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record TemplateResponse(UUID id, String templateKey, String name, String channel,
                               String eventCategory, String subjectTemplate, String bodyTemplate,
                               boolean critical, boolean active, int currentVersion,
                               Instant createdAt, Instant updatedAt) {
}
