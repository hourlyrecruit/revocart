package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddWishlistItemRequest(@NotNull(message = "Product is required") UUID productId) {
}
