package com.revocart.supportnotification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "return_policies", uniqueConstraints = {@UniqueConstraint(columnNames = {"category_id", "version"})})
public class ReturnPolicy {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "version", nullable = false)
    private Integer version;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "return_window_days", nullable = false)
    private Integer returnWindowDays;

    @Column(name = "full_refund_allowed", nullable = false)
    private Boolean fullRefundAllowed;

    @Column(name = "partial_refund_allowed", nullable = false)
    private Boolean partialRefundAllowed;

    @Column(name = "restocking_fee_percent", nullable = false)
    private BigDecimal restockingFeePercent;

    @Column(name = "policy_text", nullable = false)
    private String policyText;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ReturnPolicy() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
    public Integer getReturnWindowDays() { return returnWindowDays; }
    public void setReturnWindowDays(Integer returnWindowDays) { this.returnWindowDays = returnWindowDays; }
    public Boolean getFullRefundAllowed() { return fullRefundAllowed; }
    public void setFullRefundAllowed(Boolean fullRefundAllowed) { this.fullRefundAllowed = fullRefundAllowed; }
    public Boolean getPartialRefundAllowed() { return partialRefundAllowed; }
    public void setPartialRefundAllowed(Boolean partialRefundAllowed) { this.partialRefundAllowed = partialRefundAllowed; }
    public BigDecimal getRestockingFeePercent() { return restockingFeePercent; }
    public void setRestockingFeePercent(BigDecimal restockingFeePercent) { this.restockingFeePercent = restockingFeePercent; }
    public String getPolicyText() { return policyText; }
    public void setPolicyText(String policyText) { this.policyText = policyText; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
