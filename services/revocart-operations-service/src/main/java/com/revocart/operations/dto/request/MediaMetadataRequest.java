package com.revocart.operations.dto.request;

import java.util.Map;

public record MediaMetadataRequest(String title, String altText, String category, Map<String, Object> metadata) {
    }
