package com.revocart.operations.storage;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

public interface StorageService {

    default void store(String storageKey, InputStream content, long sizeBytes, String contentType) throws IOException {
        store(StorageVisibility.PRIVATE, storageKey, content, sizeBytes, contentType);
    }

    void store(StorageVisibility visibility, String storageKey, InputStream content, long sizeBytes,
               String contentType) throws IOException;

    default Resource load(String storageKey) {
        return load(StorageVisibility.PRIVATE, storageKey, null);
    }

    default Resource load(StorageVisibility visibility, String storageKey) {
        return load(visibility, storageKey, null);
    }

    Resource load(StorageVisibility visibility, String storageKey, String storedBucket);

    default void delete(String storageKey) {
        delete(StorageVisibility.PRIVATE, storageKey, null);
    }

    default void delete(StorageVisibility visibility, String storageKey) {
        delete(visibility, storageKey, null);
    }

    void delete(StorageVisibility visibility, String storageKey, String storedBucket);

    default boolean exists(String storageKey) {
        return exists(StorageVisibility.PRIVATE, storageKey, null);
    }

    default boolean exists(StorageVisibility visibility, String storageKey) {
        return exists(visibility, storageKey, null);
    }

    boolean exists(StorageVisibility visibility, String storageKey, String storedBucket);

    /**
     * Bucket name used for new uploads of this visibility. Returns null for non-bucket providers.
     */
    default String bucketName(StorageVisibility visibility) {
        return null;
    }
}
