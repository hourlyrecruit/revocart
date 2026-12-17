package com.revocart.operations.dto.request;

import com.revocart.operations.dto.request.ChecklistItemRequest;
import java.util.List;
import java.util.UUID;

public record ChecklistRequest(UUID categoryId, String name, List<ChecklistItemRequest> items) {
    }
