package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "promotions")
public class Promotion {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(length = 64, unique = true) private String code;
    @Column(nullable = false, length = 120) private String name;
    @Column(name = "promotion_type", nullable = false, length = 16) private String promotionType;
    @Column(name = "discount_type", nullable = false, length = 16) private String discountType;
    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2) private BigDecimal discountValue;
    @Column(name = "product_id") private UUID productId;
    @Column(name = "max_total_uses") private Integer maxTotalUses;
    @Column(name = "max_uses_per_buyer") private Integer maxUsesPerBuyer;
    @Column(name = "reserved_uses", nullable = false) private int reservedUses;
    @Column(name = "redeemed_uses", nullable = false) private int redeemedUses;
    @Column(nullable = false) private boolean active;
    @Column(name = "creation_idempotency_key", length = 128, unique = true) private String creationIdempotencyKey;
    @Column(name = "request_fingerprint", length = 64) private String requestFingerprint;
    @Column(name = "starts_at", nullable = false) private Instant startsAt;
    @Column(name = "ends_at") private Instant endsAt;
    @Version private long version;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    protected Promotion() {}
    public Promotion(String code, String name, String promotionType, String discountType,
                     BigDecimal discountValue, UUID productId, Integer maxTotalUses,
                     Integer maxUsesPerBuyer, Instant startsAt, Instant endsAt,
                     String creationIdempotencyKey, String requestFingerprint) {
        this.code = code; this.name = name; this.promotionType = promotionType;
        this.discountType = discountType; this.discountValue = discountValue; this.productId = productId;
        this.maxTotalUses = maxTotalUses; this.maxUsesPerBuyer = maxUsesPerBuyer;
        this.startsAt = startsAt; this.endsAt = endsAt; this.active = true; this.createdAt = Instant.now();
        this.creationIdempotencyKey = creationIdempotencyKey; this.requestFingerprint = requestFingerprint;
    }
    public UUID getId() { return id; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getPromotionType() { return promotionType; }
    public String getDiscountType() { return discountType; }
    public BigDecimal getDiscountValue() { return discountValue; }
    public UUID getProductId() { return productId; }
    public Integer getMaxTotalUses() { return maxTotalUses; }
    public Integer getMaxUsesPerBuyer() { return maxUsesPerBuyer; }
    public int getReservedUses() { return reservedUses; }
    public int getRedeemedUses() { return redeemedUses; }
    public boolean isActive() { return active; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public void reserve() { reservedUses++; }
    public void release() { if (reservedUses > 0) reservedUses--; }
    public void redeem() { if (reservedUses > 0) reservedUses--; redeemedUses++; }
}
