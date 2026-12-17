package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "acquisition_corrections")
public class AcquisitionCorrection {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "selling_request_id", nullable = false)
    private UUID sellingRequestId;

    @Column(name = "field_name", nullable = false, length = 100)
    private String fieldName;

    @Column(name = "corrected_value", nullable = false)
    private String correctedValue;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "recorded_by")
    private UUID recordedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AcquisitionCorrection() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSellingRequestId() { return sellingRequestId; }
    public void setSellingRequestId(UUID sellingRequestId) { this.sellingRequestId = sellingRequestId; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getCorrectedValue() { return correctedValue; }
    public void setCorrectedValue(String correctedValue) { this.correctedValue = correctedValue; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public UUID getRecordedBy() { return recordedBy; }
    public void setRecordedBy(UUID recordedBy) { this.recordedBy = recordedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
