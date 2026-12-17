package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "promotion_rules")
public class PromotionRule {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "name", nullable = false, length = 150) private String name;
    @Column(name = "applicable_product_id") private UUID applicableProductId;
    @Column(name = "applicable_category_id") private UUID applicableCategoryId;
    @Column(name = "discount_type", nullable = false, length = 20) private String discountType;
    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2) private BigDecimal discountValue;
    @Column(name = "min_quantity", nullable = false) private int minQuantity;
    @Column(name = "max_discount_amount", precision = 12, scale = 2) private BigDecimal maxDiscountAmount;
    @Column(name = "starts_at", nullable = false) private Instant startsAt;
    @Column(name = "ends_at", nullable = false) private Instant endsAt;
    @Column(name = "priority", nullable = false) private int priority;
    @Column(name = "active", nullable = false) private boolean active;
    @Column(name = "created_by") private UUID createdBy;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public PromotionRule() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public String getName() { return name; } public void setName(String v) { this.name = v; }
    public UUID getApplicableProductId() { return applicableProductId; } public void setApplicableProductId(UUID v) { this.applicableProductId = v; }
    public UUID getApplicableCategoryId() { return applicableCategoryId; } public void setApplicableCategoryId(UUID v) { this.applicableCategoryId = v; }
    public String getDiscountType() { return discountType; } public void setDiscountType(String v) { this.discountType = v; }
    public BigDecimal getDiscountValue() { return discountValue; } public void setDiscountValue(BigDecimal v) { this.discountValue = v; }
    public int getMinQuantity() { return minQuantity; } public void setMinQuantity(int v) { this.minQuantity = v; }
    public BigDecimal getMaxDiscountAmount() { return maxDiscountAmount; } public void setMaxDiscountAmount(BigDecimal v) { this.maxDiscountAmount = v; }
    public Instant getStartsAt() { return startsAt; } public void setStartsAt(Instant v) { this.startsAt = v; }
    public Instant getEndsAt() { return endsAt; } public void setEndsAt(Instant v) { this.endsAt = v; }
    public int getPriority() { return priority; } public void setPriority(int v) { this.priority = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { this.active = v; }
    public UUID getCreatedBy() { return createdBy; } public void setCreatedBy(UUID v) { this.createdBy = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}