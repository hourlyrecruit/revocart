package com.revocart.operations.dto.request;

import java.util.List;

public record ChecklistItemRequest(String itemKey, String label, String description, String responseType,
                                       List<String> options, Boolean required, Integer displayOrder) {
    }
