package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "checkout_line_snapshots")
public class CheckoutLineSnapshot {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "checkout_id", nullable = false) private UUID checkoutId;
    @Column(name = "product_id", nullable = false) private UUID productId;
    @Column(nullable = false) private int quantity;
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2) private BigDecimal unitPrice;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2) private BigDecimal discountAmount;
    @Column(name = "line_total", nullable = false, precision = 12, scale = 2) private BigDecimal lineTotal;
    protected CheckoutLineSnapshot() {}
    public CheckoutLineSnapshot(UUID checkoutId, UUID productId, int quantity, BigDecimal unitPrice,
                                BigDecimal discountAmount, BigDecimal lineTotal) {
        this.checkoutId = checkoutId; this.productId = productId; this.quantity = quantity;
        this.unitPrice = unitPrice; this.discountAmount = discountAmount; this.lineTotal = lineTotal;
    }
}
