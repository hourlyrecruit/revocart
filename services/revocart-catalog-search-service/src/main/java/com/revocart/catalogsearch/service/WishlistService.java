package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.response.WishlistItemResponse;

import java.util.List;
import java.util.UUID;

public interface WishlistService {
    List<WishlistItemResponse> list(UUID userId);

    WishlistItemResponse add(UUID userId, UUID productId);

    void remove(UUID userId, UUID productId);
}
