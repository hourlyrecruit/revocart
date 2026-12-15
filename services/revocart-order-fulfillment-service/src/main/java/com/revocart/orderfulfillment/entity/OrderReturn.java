package com.revocart.orderfulfillment.entity;

import com.revocart.orderfulfillment.domain.ReturnStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity @Table(name="order_returns")
public class OrderReturn {
    @Id private UUID id;
    @Column(name="order_id", nullable=false) private UUID orderId;
    @Column(nullable=false) private String type;
    @Column(nullable=false) private String reason;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private ReturnStatus status;
    @Column(name="replacement_order_id") private UUID replacementOrderId;
    @Column(name="refund_status") private String refundStatus;
    @Column(name="requested_by", nullable=false) private UUID requestedBy;
    @Column(name="decided_by") private UUID decidedBy;
    @Column(name="decision_reason") private String decisionReason;
    @Column(name="requested_at", nullable=false) private Instant requestedAt;
    @Column(name="decided_at") private Instant decidedAt;
    @Column(name="idempotency_key") private String idempotencyKey;
    @OneToMany(mappedBy="orderReturn", cascade=CascadeType.ALL, orphanRemoval=true)
    private List<OrderReturnItem> items = new ArrayList<>();
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public UUID getOrderId(){return orderId;} public void setOrderId(UUID v){orderId=v;}
    public String getType(){return type;} public void setType(String v){type=v;}
    public String getReason(){return reason;} public void setReason(String v){reason=v;}
    public ReturnStatus getStatus(){return status;} public void setStatus(ReturnStatus v){status=v;}
    public UUID getReplacementOrderId(){return replacementOrderId;} public void setReplacementOrderId(UUID v){replacementOrderId=v;}
    public String getRefundStatus(){return refundStatus;} public void setRefundStatus(String v){refundStatus=v;}
    public UUID getRequestedBy(){return requestedBy;} public void setRequestedBy(UUID v){requestedBy=v;}
    public UUID getDecidedBy(){return decidedBy;} public void setDecidedBy(UUID v){decidedBy=v;}
    public String getDecisionReason(){return decisionReason;} public void setDecisionReason(String v){decisionReason=v;}
    public Instant getRequestedAt(){return requestedAt;} public void setRequestedAt(Instant v){requestedAt=v;}
    public Instant getDecidedAt(){return decidedAt;} public void setDecidedAt(Instant v){decidedAt=v;}
    public String getIdempotencyKey(){return idempotencyKey;} public void setIdempotencyKey(String v){idempotencyKey=v;}
    public List<OrderReturnItem> getItems(){return items;} public void addItem(OrderReturnItem v){items.add(v);v.setOrderReturn(this);}
}
