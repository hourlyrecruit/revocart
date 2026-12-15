package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "partner_payouts")
public class PartnerPayout {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "partner_id", nullable = false)
    private UUID partnerId;
    @Column(name = "po_id", nullable = false)
    private UUID poId;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;
    @Column(name = "payout_ref", unique = true, length = 80)
    private String payoutRef;
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false, length = 32)
    private String status = "RECORDED";
    @Column(name = "approved_by_admin_id")
    private UUID approvedByAdminId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PartnerPayout() {
    }

    public PartnerPayout(UUID partnerId, UUID poId, String key, BigDecimal amount, String currency, UUID admin) {
        this.partnerId = partnerId;
        this.poId = poId;
        this.idempotencyKey = key;
        this.totalAmount = amount;
        this.currency = currency;
        this.approvedByAdminId = admin;
        this.payoutRef = "POUT-" + UUID.randomUUID();
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getPoId() {
        return poId;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getStatus() {
        return status;
    }

    public String getPayoutRef() {
        return payoutRef;
    }
}
