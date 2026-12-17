package com.revocart.reporting.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One row per export request (manual or scheduled).
 * State changes go through the markXxx methods so illegal transitions fail fast and the
 * DB constraint "COMPLETED requires s3_object_key and completed_at" is always satisfied.
 */
@Entity
@Table(name = "generated_report_jobs")
public class GeneratedReportJob {

    private static final int ERROR_MESSAGE_MAX = 1000;

    @Id
    private UUID id;

    @Column(name = "definition_id", nullable = false)
    private UUID definitionId;

    @Column(name = "schedule_id")
    private UUID scheduleId;

    @Column(name = "requested_by_admin_id", nullable = false)
    private UUID requestedByAdminId;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "filter_params", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> filterParams = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "export_format", nullable = false, length = 20)
    private ExportFormat exportFormat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportJobStatus status = ReportJobStatus.REQUESTED;

    @Column(name = "s3_object_key", length = 500)
    private String s3ObjectKey;

    @Column(name = "error_message", length = ERROR_MESSAGE_MAX)
    private String errorMessage;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (requestedAt == null) {
            requestedAt = Instant.now();
        }
        if (status == null) {
            status = ReportJobStatus.REQUESTED;
        }
    }

    public void markGenerating(Instant now) {
        transitionTo(ReportJobStatus.GENERATING);
        this.startedAt = now;
    }

    public void markCompleted(String objectKey, Instant now, Instant expiry) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException("objectKey is required to complete a report job");
        }
        transitionTo(ReportJobStatus.COMPLETED);
        this.s3ObjectKey = objectKey;
        this.completedAt = now;
        this.expiresAt = expiry;
        this.errorMessage = null;
    }

    public void markFailed(String message, Instant now) {
        transitionTo(ReportJobStatus.FAILED);
        this.completedAt = now;
        this.errorMessage = message != null && message.length() > ERROR_MESSAGE_MAX
                ? message.substring(0, ERROR_MESSAGE_MAX)
                : message;
    }

    public void markExpired() {
        transitionTo(ReportJobStatus.EXPIRED);
    }

    private void transitionTo(ReportJobStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException("Illegal report job transition " + status + " -> " + target);
        }
        this.status = target;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDefinitionId() {
        return definitionId;
    }

    public void setDefinitionId(UUID definitionId) {
        this.definitionId = definitionId;
    }

    public UUID getScheduleId() {
        return scheduleId;
    }

    public void setScheduleId(UUID scheduleId) {
        this.scheduleId = scheduleId;
    }

    public UUID getRequestedByAdminId() {
        return requestedByAdminId;
    }

    public void setRequestedByAdminId(UUID requestedByAdminId) {
        this.requestedByAdminId = requestedByAdminId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Map<String, Object> getFilterParams() {
        return filterParams;
    }

    public void setFilterParams(Map<String, Object> filterParams) {
        this.filterParams = filterParams != null ? filterParams : new HashMap<>();
    }

    public ExportFormat getExportFormat() {
        return exportFormat;
    }

    public void setExportFormat(ExportFormat exportFormat) {
        this.exportFormat = exportFormat;
    }

    public ReportJobStatus getStatus() {
        return status;
    }

    public String getS3ObjectKey() {
        return s3ObjectKey;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}