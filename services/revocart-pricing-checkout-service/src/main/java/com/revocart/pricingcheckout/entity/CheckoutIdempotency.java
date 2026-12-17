package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "checkout_idempotency")
public class CheckoutIdempotency {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "idempotency_key", nullable = false, length = 120) private String idempotencyKey;
    @Column(name = "request_hash", nullable = false, length = 64) private String requestHash;
    @Column(name = "status", nullable = false, length = 20) private String status;
    @Column(name = "order_id") private UUID orderId;
    @Column(name = "response_payload", columnDefinition = "TEXT") private String responsePayload;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public CheckoutIdempotency() {}
    public UUID getId() { return id; } public void setId(UUID v) { this.id = v; }
    public UUID getUserId() { return userId; } public void setUserId(UUID v) { this.userId = v; }
    public String getIdempotencyKey() { return idempotencyKey; } public void setIdempotencyKey(String v) { this.idempotencyKey = v; }
    public String getRequestHash() { return requestHash; } public void setRequestHash(String v) { this.requestHash = v; }
    public String getStatus() { return status; } public void setStatus(String v) { this.status = v; }
    public UUID getOrderId() { return orderId; } public void setOrderId(UUID v) { this.orderId = v; }
    public String getResponsePayload() { return responsePayload; } public void setResponsePayload(String v) { this.responsePayload = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}