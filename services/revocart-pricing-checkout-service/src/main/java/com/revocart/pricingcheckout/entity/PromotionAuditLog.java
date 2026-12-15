package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "promotion_audit_logs")
public class PromotionAuditLog {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "promotion_id", nullable = false) private UUID promotionId;
    @Column(name = "actor_id", nullable = false) private UUID actorId;
    @Column(nullable = false, length = 32) private String action;
    @Column(length = 64) private String code;
    @Column(nullable = false, columnDefinition = "text") private String details;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    protected PromotionAuditLog() {}
    public PromotionAuditLog(UUID promotionId, UUID actorId, String action, String code, String details) {
        this.promotionId = promotionId; this.actorId = actorId; this.action = action;
        this.code = code; this.details = details; this.createdAt = Instant.now();
    }
}
