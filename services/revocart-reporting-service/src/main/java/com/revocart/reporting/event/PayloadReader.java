package com.revocart.reporting.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tolerant, typed access to an event payload (a Map after JSON parsing). Upstream modules are
 * still being built, so every getter accepts a few common spellings and returns null / default
 * instead of throwing; {@link #requireUuid} is for the identifiers a projection cannot live without.
 */
public final class PayloadReader {

    private final Map<String, Object> map;

    public PayloadReader(Map<String, Object> map) {
        this.map = map == null ? Map.of() : map;
    }

    private Object first(String... keys) {
        for (String k : keys) {
            Object v = map.get(k);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    public String string(String... keys) {
        Object v = first(keys);
        return v == null ? null : v.toString();
    }

    public UUID uuid(String... keys) {
        String s = string(keys);
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(s.trim());
        } catch (IllegalArgumentException ex) {
            throw new MalformedEventException("Invalid UUID for " + String.join("/", keys) + ": " + s);
        }
    }

    public UUID requireUuid(String... keys) {
        UUID v = uuid(keys);
        if (v == null) {
            throw new MalformedEventException("Payload is missing required id " + String.join("/", keys));
        }
        return v;
    }

    public BigDecimal decimal(String... keys) {
        Object v = first(keys);
        if (v == null) {
            return null;
        }
        try {
            return new BigDecimal(v.toString());
        } catch (NumberFormatException ex) {
            throw new MalformedEventException("Invalid number for " + String.join("/", keys) + ": " + v);
        }
    }

    public BigDecimal requireDecimal(String... keys) {
        BigDecimal v = decimal(keys);
        if (v == null) {
            throw new MalformedEventException("Payload is missing required amount " + String.join("/", keys));
        }
        return v;
    }

    public int integer(int defaultValue, String... keys) {
        BigDecimal v = decimal(keys);
        return v == null ? defaultValue : v.intValue();
    }

    public Integer integerOrNull(String... keys) {
        BigDecimal v = decimal(keys);
        return v == null ? null : v.intValue();
    }

    public Instant instant(String... keys) {
        String s = string(keys);
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(s.trim());
        } catch (Exception ex) {
            throw new MalformedEventException("Invalid timestamp for " + String.join("/", keys) + ": " + s);
        }
    }

    public boolean bool(boolean defaultValue, String... keys) {
        Object v = first(keys);
        return v == null ? defaultValue : Boolean.parseBoolean(v.toString());
    }

    /** A list of sub-objects, e.g. order items. Missing or non-list values give an empty list. */
    @SuppressWarnings("unchecked")
    public List<PayloadReader> list(String... keys) {
        Object v = first(keys);
        List<PayloadReader> out = new ArrayList<>();
        if (v instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> m) {
                    out.add(new PayloadReader((Map<String, Object>) m));
                }
            }
        }
        return out;
    }
}
