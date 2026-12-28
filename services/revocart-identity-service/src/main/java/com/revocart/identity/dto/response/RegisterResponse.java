package com.revocart.identity.dto.response;

import com.revocart.identity.entity.AccountStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Registration result.")
public record RegisterResponse(
        @Schema(description = "New user ID.") UUID userId,
        @Schema(description = "Initial account status.") AccountStatus accountStatus,
        @Schema(description = "Assigned roles.") List<String> roles,
        @Schema(description = "Registration message.") String message
) {
}
