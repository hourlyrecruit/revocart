package com.revocart.orderfulfillment.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="outbox_events")
public class OutboxEvent {
    @Id private UUID id;
    @Column(name="aggregate_type", nullable=false) private String aggregateType;
    @Column(name="aggregate_id", nullable=false) private UUID aggregateId;
    @Column(name="event_type", nullable=false) private String eventType;
    @Column(nullable=false) private String topic;
    @Column(nullable=false, columnDefinition="text") private String payload;
    @Column(nullable=false) private String status;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="published_at") private Instant publishedAt;
    private int attempts;
    @PrePersist void pre(){if(createdAt==null)createdAt=Instant.now();if(status==null)status="PENDING";}
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public String getAggregateType(){return aggregateType;} public void setAggregateType(String v){aggregateType=v;}
    public UUID getAggregateId(){return aggregateId;} public void setAggregateId(UUID v){aggregateId=v;}
    public String getEventType(){return eventType;} public void setEventType(String v){eventType=v;}
    public String getTopic(){return topic;} public void setTopic(String v){topic=v;}
    public String getPayload(){return payload;} public void setPayload(String v){payload=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public Instant getCreatedAt(){return createdAt;} public Instant getPublishedAt(){return publishedAt;} public void setPublishedAt(Instant v){publishedAt=v;}
    public int getAttempts(){return attempts;} public void setAttempts(int v){attempts=v;}
}
