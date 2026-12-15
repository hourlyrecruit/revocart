package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_refund_instructions")
public class OrderRefundInstruction {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(name = "source_event_id", nullable = false, unique = true, length = 120)
    private String sourceEventId;
    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;
    @Column(name = "refund_eligible", nullable = false)
    private boolean refundEligible;
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;
    @Column(length = 500)
    private String reason;
    @Column(nullable = false)
    private boolean processed = false;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected OrderRefundInstruction() {
    }

    public OrderRefundInstruction(UUID orderId, String eventId, String eventType, boolean eligible, BigDecimal amount, String reason) {
        this.orderId = orderId;
        this.sourceEventId = eventId;
        this.eventType = eventType;
        this.refundEligible = eligible;
        this.refundAmount = amount;
        this.reason = reason;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getSourceEventId() {
        return sourceEventId;
    }

    public String getEventType() {
        return eventType;
    }

    public boolean isRefundEligible() {
        return refundEligible;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public String getReason() {
        return reason;
    }

    public boolean isProcessed() {
        return processed;
    }

    public void markProcessed() {
        processed = true;
    }
}
