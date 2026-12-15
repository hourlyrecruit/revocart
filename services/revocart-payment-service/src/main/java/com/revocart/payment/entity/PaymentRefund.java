package com.revocart.payment.entity;

import com.revocart.payment.domain.RefundStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_refunds")
public class PaymentRefund {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id")
    private PaymentTransaction payment;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;
    @Column(name = "gateway_refund_ref", unique = true, length = 80)
    private String gatewayRefundRef;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RefundStatus status;
    @Column(length = 500)
    private String reason;
    @Column(name = "initiated_by", nullable = false, length = 100)
    private String initiatedBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected PaymentRefund() {
    }

    public PaymentRefund(PaymentTransaction p, String key, BigDecimal amount, String reason, String by) {
        this.payment = p;
        this.idempotencyKey = key;
        this.amount = amount;
        this.reason = reason;
        this.initiatedBy = by;
        this.status = RefundStatus.INITIATED;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public PaymentTransaction getPayment() {
        return payment;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getGatewayRefundRef() {
        return gatewayRefundRef;
    }

    public String getReason() {
        return reason;
    }

    public void setStatus(RefundStatus s) {
        status = s;
        updatedAt = Instant.now();
    }

    public void setGatewayRefundRef(String r) {
        gatewayRefundRef = r;
    }
}
