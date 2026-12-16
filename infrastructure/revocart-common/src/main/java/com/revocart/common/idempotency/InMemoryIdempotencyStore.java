package com.revocart.common.idempotency;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory idempotency store (foundation). Replace with a database-backed store for production.
 */
@Component
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();

    private String composite(String key, String scope) {
        return scope + "::" + key;
    }

    @Override
    public Optional<IdempotencyRecord> find(String key, String scope) {
        return Optional.ofNullable(store.get(composite(key, scope)));
    }

    @Override
    public void save(IdempotencyRecord record) {
        store.put(composite(record.key(), record.scope()), record);
    }
}
