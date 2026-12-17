package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.ChecklistItemResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChecklistResponse(UUID id, UUID categoryId, int version, String name, boolean active,
                                    UUID createdBy, Instant createdAt, List<ChecklistItemResponse> items) {
    }
