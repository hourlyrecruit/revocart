package com.revocart.common.idempotency;

import java.util.Optional;

/**
 * Foundation for idempotency (OD-13). Implementations may be in-memory or database-backed.
 */
public interface IdempotencyStore {

    Optional<IdempotencyRecord> find(String key, String scope);

    void save(IdempotencyRecord record);

    record IdempotencyRecord(String key, String scope, int status, String responseBody, long createdAt) {
    }
}
