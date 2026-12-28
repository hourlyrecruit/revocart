package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create a warranty claim.")
public record CreateClaimRequest(
        @Schema(description = "Warranty entitlement ID to claim against.")
        UUID entitlementId,
        @Schema(description = "Description of the warranty issue. Must not be blank.")
        String issueDescription) {
}
