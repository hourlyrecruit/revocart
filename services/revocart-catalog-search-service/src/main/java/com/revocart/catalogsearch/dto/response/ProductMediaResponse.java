package com.revocart.catalogsearch.dto.response;

import java.util.UUID;

public record ProductMediaResponse(UUID id, UUID productId, UUID variantId, String url, String mediaType,
                                   String altText, int displayOrder, boolean primary) {
}
