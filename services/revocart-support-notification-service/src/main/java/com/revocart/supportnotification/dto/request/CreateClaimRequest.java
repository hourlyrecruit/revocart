package com.revocart.supportnotification.dto.request;

import java.util.UUID;

public record CreateClaimRequest(UUID entitlementId, String issueDescription) {
}
