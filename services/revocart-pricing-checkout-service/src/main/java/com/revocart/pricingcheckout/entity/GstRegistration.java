package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gst_registration")
public class GstRegistration {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "legal_business_name", nullable = false, length = 200) private String legalBusinessName;
    @Column(name = "business_address", nullable = false, columnDefinition = "TEXT") private String businessAddress;
    @Column(name = "gstin", nullable = false, length = 20) private String gstin;
    @Column(name = "state", nullable = false, length = 100) private String state;
    @Column(name = "state_code", length = 5) private String stateCode;
    @Column(name = "invoice_series_prefix", nullable = false, length = 20) private String invoiceSeriesPrefix;
    @Column(name = "active", nullable = false) private boolean active;
    @Column(name = "updated_by") private UUID updatedBy;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public GstRegistration() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public String getLegalBusinessName() { return legalBusinessName; } public void setLegalBusinessName(String v) { this.legalBusinessName = v; }
    public String getBusinessAddress() { return businessAddress; } public void setBusinessAddress(String v) { this.businessAddress = v; }
    public String getGstin() { return gstin; } public void setGstin(String v) { this.gstin = v; }
    public String getState() { return state; } public void setState(String v) { this.state = v; }
    public String getStateCode() { return stateCode; } public void setStateCode(String v) { this.stateCode = v; }
    public String getInvoiceSeriesPrefix() { return invoiceSeriesPrefix; } public void setInvoiceSeriesPrefix(String v) { this.invoiceSeriesPrefix = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { this.active = v; }
    public UUID getUpdatedBy() { return updatedBy; } public void setUpdatedBy(UUID v) { this.updatedBy = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}