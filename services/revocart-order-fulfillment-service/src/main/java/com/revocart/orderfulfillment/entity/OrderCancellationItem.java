package com.revocart.orderfulfillment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_cancellation_items")
public class OrderCancellationItem {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "cancellation_id", nullable = false)
    private UUID cancellationId;

    @Column(name = "order_item_id", nullable = false)
    private UUID orderItemId;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    public OrderCancellationItem() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCancellationId() { return cancellationId; }
    public void setCancellationId(UUID cancellationId) { this.cancellationId = cancellationId; }
    public UUID getOrderItemId() { return orderItemId; }
    public void setOrderItemId(UUID orderItemId) { this.orderItemId = orderItemId; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
