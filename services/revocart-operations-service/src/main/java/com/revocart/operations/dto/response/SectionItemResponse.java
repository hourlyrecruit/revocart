package com.revocart.operations.dto.response;

import java.util.UUID;

public record SectionItemResponse(UUID id, UUID productId, UUID categoryId, UUID bannerId, UUID campaignId,
                                      UUID mediaId, int displayOrder, boolean active) {
    }
