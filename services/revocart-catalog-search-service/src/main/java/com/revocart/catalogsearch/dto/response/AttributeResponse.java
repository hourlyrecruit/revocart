package com.revocart.catalogsearch.dto.response;

import java.util.UUID;

public record AttributeResponse(UUID id, String name, String slug, String dataType, String unit,
                                boolean filterable, int displayOrder, boolean active) {
}
