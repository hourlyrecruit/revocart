package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupon_redemptions", uniqueConstraints = @UniqueConstraint(columnNames = {"promotion_id", "checkout_id"}))
public class CouponRedemption {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "promotion_id", nullable = false) private UUID promotionId;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(name = "checkout_id", nullable = false) private UUID checkoutId;
    @Column(nullable = false, length = 16) private String status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected CouponRedemption() {}
    public CouponRedemption(UUID promotionId, UUID buyerId, UUID checkoutId) {
        this.promotionId = promotionId; this.buyerId = buyerId; this.checkoutId = checkoutId;
        this.status = "RESERVED"; this.createdAt = Instant.now(); this.updatedAt = this.createdAt;
    }
    public UUID getCheckoutId() { return checkoutId; }
    public UUID getPromotionId() { return promotionId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; this.updatedAt = Instant.now(); }
}
