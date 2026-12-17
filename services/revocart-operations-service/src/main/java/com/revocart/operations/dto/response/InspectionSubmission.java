package com.revocart.operations.dto.response;

import java.util.Map;
import java.util.UUID;

public record InspectionSubmission(UUID checklistId, String outcome, String findings,
                                       Map<String, Object> responses) {
    }
