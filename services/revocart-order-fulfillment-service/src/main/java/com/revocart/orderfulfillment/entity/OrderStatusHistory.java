package com.revocart.orderfulfillment.entity;

import com.revocart.orderfulfillment.domain.OrderStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="order_status_history")
public class OrderStatusHistory {
    @Id private UUID id;
    @Column(name="order_id", nullable=false) private UUID orderId;
    @Enumerated(EnumType.STRING) @Column(name="from_status") private OrderStatus fromStatus;
    @Enumerated(EnumType.STRING) @Column(name="to_status", nullable=false) private OrderStatus toStatus;
    @Column(name="actor_id") private String actorId;
    @Column(name="actor_type", nullable=false) private String actorType;
    private String reason;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public UUID getOrderId(){return orderId;} public void setOrderId(UUID v){orderId=v;}
    public OrderStatus getFromStatus(){return fromStatus;} public void setFromStatus(OrderStatus v){fromStatus=v;}
    public OrderStatus getToStatus(){return toStatus;} public void setToStatus(OrderStatus v){toStatus=v;}
    public String getActorId(){return actorId;} public void setActorId(String v){actorId=v;}
    public String getActorType(){return actorType;} public void setActorType(String v){actorType=v;}
    public String getReason(){return reason;} public void setReason(String v){reason=v;}
    public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
