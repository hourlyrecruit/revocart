package com.revocart.operations.service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Proposed used-mobile acquisition state machine. All transitions are validated
 * server-side; history is append-only and stores separate customer/internals text.
 */
public final class AcquisitionStatus {

    public static final String SUBMITTED = "SUBMITTED";
    public static final String UNDER_REVIEW = "UNDER_REVIEW";
    public static final String CONTACT_PENDING = "CONTACT_PENDING";
    public static final String CONTACTED = "CONTACTED";
    public static final String VISIT_SCHEDULED = "VISIT_SCHEDULED";
    public static final String INSPECTION_IN_PROGRESS = "INSPECTION_IN_PROGRESS";
    public static final String INSPECTION_COMPLETED = "INSPECTION_COMPLETED";
    public static final String OFFER_MADE = "OFFER_MADE";
    public static final String CUSTOMER_ACCEPTED = "CUSTOMER_ACCEPTED";
    public static final String DEVICE_COLLECTED = "DEVICE_COLLECTED";
    public static final String PAYMENT_PENDING = "PAYMENT_PENDING";
    public static final String PAYMENT_COMPLETED = "PAYMENT_COMPLETED";
    public static final String COMPLETED = "COMPLETED";

    public static final String REJECTED = "REJECTED";
    public static final String CUSTOMER_CANCELLED = "CUSTOMER_CANCELLED";
    public static final String CUSTOMER_UNAVAILABLE = "CUSTOMER_UNAVAILABLE";
    public static final String VISIT_RESCHEDULED = "VISIT_RESCHEDULED";
    public static final String OFFER_DECLINED = "OFFER_DECLINED";
    public static final String INSPECTION_FAILED = "INSPECTION_FAILED";
    public static final String PAYMENT_FAILED = "PAYMENT_FAILED";

    public static final List<String> ALL_STATUSES = List.of(
            SUBMITTED, UNDER_REVIEW, CONTACT_PENDING, CONTACTED, VISIT_SCHEDULED,
            INSPECTION_IN_PROGRESS, INSPECTION_COMPLETED, OFFER_MADE, CUSTOMER_ACCEPTED,
            DEVICE_COLLECTED, PAYMENT_PENDING, PAYMENT_COMPLETED, COMPLETED,
            REJECTED, CUSTOMER_CANCELLED, CUSTOMER_UNAVAILABLE, VISIT_RESCHEDULED,
            OFFER_DECLINED, INSPECTION_FAILED, PAYMENT_FAILED
    );

    /** Statuses that can be set through the generic admin status endpoint without extra payload. */
    public static final Set<String> GENERIC_ADMIN_TARGETS = Set.of(
            UNDER_REVIEW, CONTACT_PENDING, CONTACTED, CUSTOMER_UNAVAILABLE, REJECTED,
            CUSTOMER_CANCELLED, INSPECTION_FAILED, COMPLETED
    );

    private static final Map<String, Set<String>> TRANSITIONS = buildTransitions();

    private static final Map<String, String> DEFAULT_CUSTOMER_DESCRIPTIONS = buildDescriptions();

    private AcquisitionStatus() {
    }

    private static Map<String, Set<String>> buildTransitions() {
        Map<String, Set<String>> map = new LinkedHashMap<>();
        map.put(SUBMITTED, Set.of(UNDER_REVIEW, CONTACT_PENDING, REJECTED, CUSTOMER_CANCELLED));
        map.put(UNDER_REVIEW, Set.of(CONTACT_PENDING, CONTACTED, REJECTED, CUSTOMER_CANCELLED));
        map.put(CONTACT_PENDING, Set.of(CONTACTED, CUSTOMER_UNAVAILABLE, REJECTED, CUSTOMER_CANCELLED));
        map.put(CONTACTED, Set.of(VISIT_SCHEDULED, CUSTOMER_UNAVAILABLE, REJECTED, CUSTOMER_CANCELLED));
        map.put(VISIT_SCHEDULED, Set.of(INSPECTION_IN_PROGRESS, CUSTOMER_UNAVAILABLE, REJECTED, CUSTOMER_CANCELLED));
        map.put(INSPECTION_IN_PROGRESS, Set.of(INSPECTION_COMPLETED, INSPECTION_FAILED, CUSTOMER_CANCELLED));
        map.put(INSPECTION_COMPLETED, Set.of(OFFER_MADE, REJECTED, CUSTOMER_CANCELLED));
        map.put(OFFER_MADE, Set.of(CUSTOMER_ACCEPTED, OFFER_DECLINED, CUSTOMER_CANCELLED));
        map.put(CUSTOMER_ACCEPTED, Set.of(DEVICE_COLLECTED));
        map.put(DEVICE_COLLECTED, Set.of(PAYMENT_PENDING));
        map.put(PAYMENT_PENDING, Set.of(PAYMENT_COMPLETED, PAYMENT_FAILED));
        map.put(PAYMENT_FAILED, Set.of(PAYMENT_PENDING, CUSTOMER_UNAVAILABLE));
        map.put(PAYMENT_COMPLETED, Set.of(COMPLETED));
        map.put(COMPLETED, Set.of());
        map.put(REJECTED, Set.of());
        map.put(CUSTOMER_CANCELLED, Set.of());
        map.put(CUSTOMER_UNAVAILABLE, Set.of());
        map.put(VISIT_RESCHEDULED, Set.of(VISIT_SCHEDULED, CUSTOMER_CANCELLED, CUSTOMER_UNAVAILABLE));
        map.put(OFFER_DECLINED, Set.of());
        map.put(INSPECTION_FAILED, Set.of());
        return map;
    }

    private static Map<String, String> buildDescriptions() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(SUBMITTED, "Your selling request has been submitted and is awaiting review.");
        map.put(UNDER_REVIEW, "Our team is reviewing your device details.");
        map.put(CONTACT_PENDING, "We will contact you shortly to confirm the next steps.");
        map.put(CONTACTED, "Our team has reached out to confirm your visit preference.");
        map.put(VISIT_SCHEDULED, "Your device visit has been scheduled.");
        map.put(INSPECTION_IN_PROGRESS, "The device inspection is currently in progress.");
        map.put(INSPECTION_COMPLETED, "Device inspection is complete and our team is preparing an offer.");
        map.put(OFFER_MADE, "We have made a final offer for your device. Please review and respond.");
        map.put(CUSTOMER_ACCEPTED, "You accepted the offer. We will collect the device next.");
        map.put(DEVICE_COLLECTED, "The device has been collected. Payout processing will begin shortly.");
        map.put(PAYMENT_PENDING, "Your payout is being processed.");
        map.put(PAYMENT_COMPLETED, "Your payout has been completed.");
        map.put(COMPLETED, "Your selling request is complete. Thank you for choosing RevoCart.");
        map.put(REJECTED, "We are unable to proceed with this selling request.");
        map.put(CUSTOMER_CANCELLED, "This selling request was cancelled.");
        map.put(CUSTOMER_UNAVAILABLE, "The visit could not be completed because the customer was unavailable.");
        map.put(VISIT_RESCHEDULED, "Your device visit has been rescheduled.");
        map.put(OFFER_DECLINED, "The offer was declined and this selling request is closed.");
        map.put(INSPECTION_FAILED, "The device did not pass inspection.");
        map.put(PAYMENT_FAILED, "The payout could not be completed. We will retry the payment.");
        return map;
    }

    public static boolean isKnown(String status) {
        return status != null && TRANSITIONS.containsKey(status);
    }

    public static boolean canTransition(String from, String to) {
        return from != null && to != null && TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static Set<String> allowedNext(String from) {
        return new LinkedHashSet<>(TRANSITIONS.getOrDefault(from, Set.of()));
    }

    public static String defaultDescription(String target) {
        return DEFAULT_CUSTOMER_DESCRIPTIONS.getOrDefault(target,
                "Your selling request status was updated to " + target + ".");
    }

    public static boolean isTerminal(String status) {
        return TRANSITIONS.getOrDefault(status, Set.of()).isEmpty();
    }

    public static boolean canCustomerCancel(String status) {
        return Set.of(SUBMITTED, UNDER_REVIEW, CONTACT_PENDING, CONTACTED, VISIT_SCHEDULED,
                INSPECTION_IN_PROGRESS, INSPECTION_COMPLETED, OFFER_MADE).contains(status);
    }
}
