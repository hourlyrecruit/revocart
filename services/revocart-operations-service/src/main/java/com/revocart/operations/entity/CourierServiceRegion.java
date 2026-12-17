package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "courier_service_regions")
public class CourierServiceRegion {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "courier_id", nullable = false)
    private UUID courierId;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "pincode_prefix", length = 10)
    private String pincodePrefix;

    @Column(name = "base_cost", nullable = false)
    private BigDecimal baseCost;

    @Column(name = "eta_min_days", nullable = false)
    private Integer etaMinDays;

    @Column(name = "eta_max_days", nullable = false)
    private Integer etaMaxDays;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public CourierServiceRegion() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCourierId() { return courierId; }
    public void setCourierId(UUID courierId) { this.courierId = courierId; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getPincodePrefix() { return pincodePrefix; }
    public void setPincodePrefix(String pincodePrefix) { this.pincodePrefix = pincodePrefix; }
    public BigDecimal getBaseCost() { return baseCost; }
    public void setBaseCost(BigDecimal baseCost) { this.baseCost = baseCost; }
    public Integer getEtaMinDays() { return etaMinDays; }
    public void setEtaMinDays(Integer etaMinDays) { this.etaMinDays = etaMinDays; }
    public Integer getEtaMaxDays() { return etaMaxDays; }
    public void setEtaMaxDays(Integer etaMaxDays) { this.etaMaxDays = etaMaxDays; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
