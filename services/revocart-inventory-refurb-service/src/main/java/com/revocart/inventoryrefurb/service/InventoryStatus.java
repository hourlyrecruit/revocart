package com.revocart.inventoryrefurb.service;

import java.util.Map;
import java.util.Set;

/**
 * Proposed RevoCart-owned inventory unit lifecycle.
 * Devices never become AVAILABLE (sellable) until inspection, required quality checks,
 * refurbishment (when required) and explicit inventory approval have completed.
 */
public final class InventoryStatus {

    public static final String INTAKE_PENDING = "INTAKE_PENDING";
    public static final String REFURBISHMENT_REQUIRED = "REFURBISHMENT_REQUIRED";
    public static final String REFURB_IN_PROGRESS = "REFURB_IN_PROGRESS";
    public static final String QUALITY_APPROVAL = "QUALITY_APPROVAL";
    public static final String AVAILABLE = "AVAILABLE";
    public static final String RESERVED = "RESERVED";
    public static final String SOLD = "SOLD";
    public static final String SCRAPPED = "SCRAPPED";

    public static final Set<String> ALL = Set.of(
            INTAKE_PENDING, REFURBISHMENT_REQUIRED, REFURB_IN_PROGRESS,
            QUALITY_APPROVAL, AVAILABLE, RESERVED, SOLD, SCRAPPED
    );

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            INTAKE_PENDING, Set.of(REFURBISHMENT_REQUIRED, QUALITY_APPROVAL, SCRAPPED),
            REFURBISHMENT_REQUIRED, Set.of(REFURB_IN_PROGRESS, SCRAPPED),
            REFURB_IN_PROGRESS, Set.of(QUALITY_APPROVAL, SCRAPPED),
            QUALITY_APPROVAL, Set.of(REFURBISHMENT_REQUIRED, AVAILABLE, SCRAPPED),
            AVAILABLE, Set.of(RESERVED, SCRAPPED),
            RESERVED, Set.of(AVAILABLE, SOLD, SCRAPPED),
            SOLD, Set.of(AVAILABLE),
            SCRAPPED, Set.of()
    );

    private InventoryStatus() {
    }

    public static boolean canTransition(String from, String to) {
        if (from == null || to == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static boolean isSellable(String status) {
        return AVAILABLE.equals(status);
    }
}
