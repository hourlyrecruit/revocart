package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record InspectionResponse(UUID id, UUID inspectorId, String outcome, String notes, Instant inspectedAt) {
}
