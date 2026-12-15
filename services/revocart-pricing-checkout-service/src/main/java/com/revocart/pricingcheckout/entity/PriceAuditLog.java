package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "price_audit_logs")
public class PriceAuditLog {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "product_id", nullable = false) private UUID productId;
    @Column(name = "actor_id", nullable = false) private UUID actorId;
    @Column(nullable = false, length = 32) private String action;
    @Column(name = "old_mrp", precision = 12, scale = 2) private BigDecimal oldMrp;
    @Column(name = "old_selling_price", precision = 12, scale = 2) private BigDecimal oldSellingPrice;
    @Column(name = "new_mrp", precision = 12, scale = 2) private BigDecimal newMrp;
    @Column(name = "new_selling_price", precision = 12, scale = 2) private BigDecimal newSellingPrice;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    protected PriceAuditLog() {}
    public PriceAuditLog(UUID productId, UUID actorId, String action, BigDecimal oldMrp,
                         BigDecimal oldSellingPrice, BigDecimal newMrp, BigDecimal newSellingPrice) {
        this.productId = productId; this.actorId = actorId; this.action = action;
        this.oldMrp = oldMrp; this.oldSellingPrice = oldSellingPrice;
        this.newMrp = newMrp; this.newSellingPrice = newSellingPrice; this.createdAt = Instant.now();
    }
}
