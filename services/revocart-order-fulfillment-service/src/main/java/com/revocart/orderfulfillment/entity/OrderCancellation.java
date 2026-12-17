package com.revocart.orderfulfillment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_cancellations")
public class OrderCancellation {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "cancellation_reference", nullable = false, unique = true, length = 50)
    private String cancellationReference;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "cancellation_type", nullable = false, length = 20)
    private String cancellationType;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public OrderCancellation() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCancellationReference() { return cancellationReference; }
    public void setCancellationReference(String cancellationReference) { this.cancellationReference = cancellationReference; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public String getCancellationType() { return cancellationType; }
    public void setCancellationType(String cancellationType) { this.cancellationType = cancellationType; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
