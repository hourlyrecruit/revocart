package com.revocart.operations.dto.request;

import java.util.UUID;

public record SectionItemRequest(UUID productId, UUID categoryId, UUID bannerId, UUID campaignId,
                                     UUID mediaId, Integer displayOrder) {
    }
