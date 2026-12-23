package com.revocart.operations.storage;

import java.util.Locale;

/**
 * Business classification of a stored object. PUBLIC objects go to the public bucket,
 * PRIVATE objects go to the private bucket.
 */
public enum StorageVisibility {
    PUBLIC,
    PRIVATE;

    public static StorageVisibility from(String value) {
        if (value == null || value.isBlank()) {
            return PRIVATE;
        }
        return StorageVisibility.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
