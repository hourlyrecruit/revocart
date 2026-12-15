package com.revocart.orderfulfillment.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="order_return_items")
public class OrderReturnItem {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="return_id", nullable=false) private OrderReturn orderReturn;
    @Column(name="order_item_id", nullable=false) private UUID orderItemId;
    private int quantity;
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public OrderReturn getOrderReturn(){return orderReturn;} public void setOrderReturn(OrderReturn v){orderReturn=v;}
    public UUID getOrderItemId(){return orderItemId;} public void setOrderItemId(UUID v){orderItemId=v;}
    public int getQuantity(){return quantity;} public void setQuantity(int v){quantity=v;}
}
