package com.revocart.catalogsearch.dto.request;

import java.util.UUID;

public record AttributeRequest(String name, String slug, String dataType, String unit, Boolean filterable,
                               Integer displayOrder) {
}
