package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tax_configurations")
public class TaxConfiguration {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "category_id") private UUID categoryId;
    @Column(name = "product_id") private UUID productId;
    @Column(name = "hsn_sac", nullable = false, length = 20) private String hsnSac;
    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2) private BigDecimal gstRate;
    @Column(name = "active", nullable = false) private boolean active;
    @Column(name = "created_by") private UUID createdBy;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public TaxConfiguration() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public UUID getCategoryId() { return categoryId; } public void setCategoryId(UUID v) { this.categoryId = v; }
    public UUID getProductId() { return productId; } public void setProductId(UUID v) { this.productId = v; }
    public String getHsnSac() { return hsnSac; } public void setHsnSac(String v) { this.hsnSac = v; }
    public BigDecimal getGstRate() { return gstRate; } public void setGstRate(BigDecimal v) { this.gstRate = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { this.active = v; }
    public UUID getCreatedBy() { return createdBy; } public void setCreatedBy(UUID v) { this.createdBy = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}