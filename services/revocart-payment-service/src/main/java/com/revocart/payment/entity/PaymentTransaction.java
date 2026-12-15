package com.revocart.payment.entity;

import com.revocart.payment.domain.PaymentStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_transactions", indexes = {
        @Index(name = "idx_payment_order_id", columnList = "order_id"),
        @Index(name = "idx_payment_buyer_id", columnList = "buyer_id")
})
public class PaymentTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;
    @Column(name = "gateway_provider", nullable = false, length = 32)
    private String gatewayProvider = "RAZORPAY";
    @Column(name = "gateway_order_ref", unique = true, length = 80)
    private String gatewayOrderRef;
    @Column(name = "gateway_payment_ref", unique = true, length = 80)
    private String gatewayPaymentRef;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status;
    @Version
    private long version;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentTransaction() {
    }

    public PaymentTransaction(UUID orderId, UUID buyerId, String idempotencyKey, BigDecimal amount, String currency) {
        this.orderId = orderId;
        this.buyerId = buyerId;
        this.idempotencyKey = idempotencyKey;
        this.amount = amount;
        this.currency = currency;
        this.status = PaymentStatus.CREATED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getGatewayOrderRef() {
        return gatewayOrderRef;
    }

    public String getGatewayPaymentRef() {
        return gatewayPaymentRef;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setGatewayOrderRef(String v) {
        gatewayOrderRef = v;
    }

    public void setGatewayPaymentRef(String v) {
        gatewayPaymentRef = v;
    }

    public void setStatus(PaymentStatus v) {
        status = v;
        updatedAt = Instant.now();
    }
}
