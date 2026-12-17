package com.revocart.supportnotification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "\"returns\"")
public class Return {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "return_reference", nullable = false, length = 40)
    private String returnReference;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "order_number", nullable = false, length = 40)
    private String orderNumber;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "return_method", nullable = false, length = 20)
    private String returnMethod;

    @Column(name = "pickup_address")
    private String pickupAddress;

    @Column(name = "pickup_scheduled_at")
    private Instant pickupScheduledAt;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "policy_id")
    private UUID policyId;

    @Column(name = "policy_version")
    private Integer policyVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Return() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getReturnReference() { return returnReference; }
    public void setReturnReference(String returnReference) { this.returnReference = returnReference; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReturnMethod() { return returnMethod; }
    public void setReturnMethod(String returnMethod) { this.returnMethod = returnMethod; }
    public String getPickupAddress() { return pickupAddress; }
    public void setPickupAddress(String pickupAddress) { this.pickupAddress = pickupAddress; }
    public Instant getPickupScheduledAt() { return pickupScheduledAt; }
    public void setPickupScheduledAt(Instant pickupScheduledAt) { this.pickupScheduledAt = pickupScheduledAt; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public UUID getPolicyId() { return policyId; }
    public void setPolicyId(UUID policyId) { this.policyId = policyId; }
    public Integer getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(Integer policyVersion) { this.policyVersion = policyVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
