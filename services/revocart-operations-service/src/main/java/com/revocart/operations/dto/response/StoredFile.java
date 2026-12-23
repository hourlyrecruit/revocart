package com.revocart.operations.dto.response;

import com.revocart.operations.storage.StorageVisibility;

public record StoredFile(String storageKey, String originalFilename, String contentType, long sizeBytes,
                         StorageVisibility visibility, String bucket) {
}
