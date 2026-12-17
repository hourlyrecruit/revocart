package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipping_rates")
public class ShippingRate {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "zone_id", nullable = false) private UUID zoneId;
    @Column(name = "rate_type", nullable = false, length = 20) private String rateType;
    @Column(name = "courier_provider", length = 100) private String courierProvider;
    @Column(name = "base_rate", nullable = false, precision = 12, scale = 2) private BigDecimal baseRate;
    @Column(name = "free_shipping_threshold", precision = 12, scale = 2) private BigDecimal freeShippingThreshold;
    @Column(name = "subsidy_type", nullable = false, length = 20) private String subsidyType;
    @Column(name = "subsidy_value", nullable = false, precision = 12, scale = 2) private BigDecimal subsidyValue;
    @Column(name = "eta_min_days", nullable = false) private int etaMinDays;
    @Column(name = "eta_max_days", nullable = false) private int etaMaxDays;
    @Column(name = "active", nullable = false) private boolean active;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public ShippingRate() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public UUID getZoneId() { return zoneId; } public void setZoneId(UUID v) { this.zoneId = v; }
    public String getRateType() { return rateType; } public void setRateType(String v) { this.rateType = v; }
    public String getCourierProvider() { return courierProvider; } public void setCourierProvider(String v) { this.courierProvider = v; }
    public BigDecimal getBaseRate() { return baseRate; } public void setBaseRate(BigDecimal v) { this.baseRate = v; }
    public BigDecimal getFreeShippingThreshold() { return freeShippingThreshold; } public void setFreeShippingThreshold(BigDecimal v) { this.freeShippingThreshold = v; }
    public String getSubsidyType() { return subsidyType; } public void setSubsidyType(String v) { this.subsidyType = v; }
    public BigDecimal getSubsidyValue() { return subsidyValue; } public void setSubsidyValue(BigDecimal v) { this.subsidyValue = v; }
    public int getEtaMinDays() { return etaMinDays; } public void setEtaMinDays(int v) { this.etaMinDays = v; }
    public int getEtaMaxDays() { return etaMaxDays; } public void setEtaMaxDays(int v) { this.etaMaxDays = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { this.active = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}