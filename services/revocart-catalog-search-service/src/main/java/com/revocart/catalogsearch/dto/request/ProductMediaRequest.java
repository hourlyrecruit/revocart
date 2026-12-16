package com.revocart.catalogsearch.dto.request;

import java.util.UUID;

public record ProductMediaRequest(UUID variantId, String url, String mediaType, String altText,
                                  Integer displayOrder, Boolean primaryMedia) {
}
