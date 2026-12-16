package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record PreferenceResponse(UUID id, UUID principalId, String principalType, String eventCategory,
                                 String channel, boolean enabled, Instant updatedAt) {
}
