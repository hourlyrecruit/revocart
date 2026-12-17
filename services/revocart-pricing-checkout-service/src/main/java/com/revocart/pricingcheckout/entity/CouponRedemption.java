package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupon_redemptions")
public class CouponRedemption {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "coupon_id", nullable = false) private UUID couponId;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "checkout_reference", nullable = false, unique = true, length = 80) private String checkoutReference;
    @Column(name = "order_id") private UUID orderId;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2) private BigDecimal discountAmount;
    @Column(name = "status", nullable = false, length = 20) private String status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public CouponRedemption() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public UUID getCouponId() { return couponId; } public void setCouponId(UUID v) { this.couponId = v; }
    public UUID getUserId() { return userId; } public void setUserId(UUID v) { this.userId = v; }
    public String getCheckoutReference() { return checkoutReference; } public void setCheckoutReference(String v) { this.checkoutReference = v; }
    public UUID getOrderId() { return orderId; } public void setOrderId(UUID v) { this.orderId = v; }
    public BigDecimal getDiscountAmount() { return discountAmount; } public void setDiscountAmount(BigDecimal v) { this.discountAmount = v; }
    public String getStatus() { return status; } public void setStatus(String v) { this.status = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}