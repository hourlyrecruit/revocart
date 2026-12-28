package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a notification template.")
public record TemplateRequest(
        @Schema(description = "Template key. It must be unique for the channel.")
        String templateKey,
        @Schema(description = "Template display name.")
        String name,
        @Schema(description = "Delivery channel: EMAIL, SMS or IN_APP.")
        String channel,
        @Schema(description = "Event category key used to match notifications.")
        String eventCategory,
        @Schema(description = "Optional subject template.")
        String subjectTemplate,
        @Schema(description = "Message body template.")
        String bodyTemplate,
        @Schema(description = "Optional flag. True marks notifications from this template as critical.")
        Boolean critical,
        @Schema(description = "Optional active flag. Defaults to true.")
        Boolean active,
        @Schema(description = "Optional note for the template version.")
        String changeNote) {
}
