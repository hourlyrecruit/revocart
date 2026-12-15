package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "retail_prices")
public class RetailPrice {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "product_id", nullable = false)
    private UUID productId;
    @Column(name = "base_mrp", precision = 12, scale = 2)
    private BigDecimal baseMrp;
    @Column(name = "selling_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal sellingPrice;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;
    @Column(name = "effective_to")
    private Instant effectiveTo;
    @Version
    private long version;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RetailPrice() {}

    public RetailPrice(UUID productId, BigDecimal baseMrp, BigDecimal sellingPrice, String currency, Instant effectiveFrom) {
        this.productId = productId;
        this.baseMrp = baseMrp;
        this.sellingPrice = sellingPrice;
        this.currency = currency;
        this.effectiveFrom = effectiveFrom;
        this.createdAt = effectiveFrom;
        this.updatedAt = effectiveFrom;
    }

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public BigDecimal getBaseMrp() { return baseMrp; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public String getCurrency() { return currency; }
    public Instant getEffectiveFrom() { return effectiveFrom; }
    public Instant getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(Instant effectiveTo) { this.effectiveTo = effectiveTo; }
}
