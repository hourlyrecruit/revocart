package com.revocart.supportnotification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "warranty_claims")
public class WarrantyClaim {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "claim_reference", nullable = false, length = 40, unique = true)
    private String claimReference;

    @Column(name = "entitlement_id", nullable = false)
    private UUID entitlementId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "issue_description", nullable = false)
    private String issueDescription;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "resolution", length = 30)
    private String resolution;

    @Column(name = "resolution_notes")
    private String resolutionNotes;

    @Column(name = "inspection_outcome", length = 30)
    private String inspectionOutcome;

    @Column(name = "inspection_notes")
    private String inspectionNotes;

    @Column(name = "additional_charge_required", nullable = false)
    private Boolean additionalChargeRequired;

    @Column(name = "additional_charge_amount", nullable = false)
    private BigDecimal additionalChargeAmount;

    @Column(name = "additional_charge_status", nullable = false, length = 20)
    private String additionalChargeStatus;

    @Column(name = "refund_amount", nullable = false)
    private BigDecimal refundAmount;

    @Column(name = "cost_amount", nullable = false)
    private BigDecimal costAmount;

    @Column(name = "cost_notes")
    private String costNotes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    public WarrantyClaim() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getClaimReference() { return claimReference; }
    public void setClaimReference(String claimReference) { this.claimReference = claimReference; }
    public UUID getEntitlementId() { return entitlementId; }
    public void setEntitlementId(UUID entitlementId) { this.entitlementId = entitlementId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getIssueDescription() { return issueDescription; }
    public void setIssueDescription(String issueDescription) { this.issueDescription = issueDescription; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getResolution() { return resolution; }
    public void setResolution(String resolution) { this.resolution = resolution; }
    public String getResolutionNotes() { return resolutionNotes; }
    public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }
    public String getInspectionOutcome() { return inspectionOutcome; }
    public void setInspectionOutcome(String inspectionOutcome) { this.inspectionOutcome = inspectionOutcome; }
    public String getInspectionNotes() { return inspectionNotes; }
    public void setInspectionNotes(String inspectionNotes) { this.inspectionNotes = inspectionNotes; }
    public Boolean getAdditionalChargeRequired() { return additionalChargeRequired; }
    public void setAdditionalChargeRequired(Boolean additionalChargeRequired) { this.additionalChargeRequired = additionalChargeRequired; }
    public BigDecimal getAdditionalChargeAmount() { return additionalChargeAmount; }
    public void setAdditionalChargeAmount(BigDecimal additionalChargeAmount) { this.additionalChargeAmount = additionalChargeAmount; }
    public String getAdditionalChargeStatus() { return additionalChargeStatus; }
    public void setAdditionalChargeStatus(String additionalChargeStatus) { this.additionalChargeStatus = additionalChargeStatus; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public BigDecimal getCostAmount() { return costAmount; }
    public void setCostAmount(BigDecimal costAmount) { this.costAmount = costAmount; }
    public String getCostNotes() { return costNotes; }
    public void setCostNotes(String costNotes) { this.costNotes = costNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}
