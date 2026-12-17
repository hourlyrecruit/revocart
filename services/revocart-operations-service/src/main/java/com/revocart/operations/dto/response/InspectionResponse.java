package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record InspectionResponse(UUID id, UUID sellingRequestId, UUID checklistId, int checklistVersion,
                                     String outcome, String findings, Map<String, Object> responses,
                                     UUID inspectorId, Instant createdAt) {
    }
