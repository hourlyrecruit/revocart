package com.revocart.operations.dto.request;

import java.util.UUID;

public record BannerRequest(String title, UUID imageMediaId, String targetUrl, String startsAt, String endsAt,
                                Integer displayOrder) {
    }
