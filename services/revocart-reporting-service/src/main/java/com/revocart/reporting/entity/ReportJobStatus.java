package com.revocart.reporting.entity;

/**
 * Lifecycle: REQUESTED -> GENERATING -> COMPLETED | FAILED; COMPLETED -> EXPIRED.
 * Mirrors the CHECK constraint on generated_report_jobs.status.
 */
public enum ReportJobStatus {
    REQUESTED,
    GENERATING,
    COMPLETED,
    FAILED,
    EXPIRED;

    public boolean canTransitionTo(ReportJobStatus target) {
        return switch (this) {
            case REQUESTED -> target == GENERATING;
            case GENERATING -> target == COMPLETED || target == FAILED;
            case COMPLETED -> target == EXPIRED;
            case FAILED, EXPIRED -> false;
        };
    }
}