package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "acquisition_inspections")
public class AcquisitionInspection {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "selling_request_id", nullable = false)
    private UUID sellingRequestId;

    @Column(name = "outcome", nullable = false, length = 30)
    private String outcome;

    @Column(name = "findings")
    private String findings;

    @Column(name = "responses")
    private String responses;

    @Column(name = "inspector_id")
    private UUID inspectorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AcquisitionInspection() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSellingRequestId() { return sellingRequestId; }
    public void setSellingRequestId(UUID sellingRequestId) { this.sellingRequestId = sellingRequestId; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
    public String getFindings() { return findings; }
    public void setFindings(String findings) { this.findings = findings; }
    public String getResponses() { return responses; }
    public void setResponses(String responses) { this.responses = responses; }
    public UUID getInspectorId() { return inspectorId; }
    public void setInspectorId(UUID inspectorId) { this.inspectorId = inspectorId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
