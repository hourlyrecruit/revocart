package com.revocart.operations.dto.response;

public record StoredFile(String storageKey, String originalFilename, String contentType, long sizeBytes) {
    }
