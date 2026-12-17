package com.revocart.operations.dto.response;

import java.util.List;
import java.util.UUID;

public record ChecklistItemResponse(UUID id, String itemKey, String label, String description,
                                        String responseType, List<String> options, boolean required,
                                        int displayOrder) {
    }
