package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "event_type", nullable = false, length = 160) private String eventType;
    @Column(nullable = false, length = 200) private String topic;
    @Column(name = "aggregate_id", nullable = false) private UUID aggregateId;
    @Column(nullable = false, columnDefinition = "text") private String payload;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "published_at") private Instant publishedAt;
    protected OutboxEvent() {}
    public OutboxEvent(String eventType, String topic, UUID aggregateId, String payload) {
        this.eventType = eventType; this.topic = topic; this.aggregateId = aggregateId; this.payload = payload; this.createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public String getEventType() { return eventType; }
    public String getTopic() { return topic; }
    public UUID getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
    public void published() { publishedAt = Instant.now(); }
}
