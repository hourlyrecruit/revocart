package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipping_zones")
public class ShippingZone {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "name", nullable = false, length = 150) private String name;
    @Column(name = "country", nullable = false, length = 100) private String country;
    @Column(name = "state", length = 100) private String state;
    @Column(name = "city", length = 100) private String city;
    @Column(name = "pincode_prefix", length = 10) private String pincodePrefix;
    @Column(name = "active", nullable = false) private boolean active;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public ShippingZone() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public String getName() { return name; } public void setName(String v) { this.name = v; }
    public String getCountry() { return country; } public void setCountry(String v) { this.country = v; }
    public String getState() { return state; } public void setState(String v) { this.state = v; }
    public String getCity() { return city; } public void setCity(String v) { this.city = v; }
    public String getPincodePrefix() { return pincodePrefix; } public void setPincodePrefix(String v) { this.pincodePrefix = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { this.active = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}