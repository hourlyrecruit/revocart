package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events", indexes = @Index(name = "idx_outbox_unpublished", columnList = "published_at,created_at"))
public class OutboxEvent {
    @Id
    private UUID id;
    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;
    @Column(nullable = false, length = 150)
    private String topic;
    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;
    @Column(nullable = false, columnDefinition = "text")
    private String payload;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(nullable = false)
    private int attempts = 0;

    protected OutboxEvent() {
    }

    public OutboxEvent(String type, String topic, String aggregateId, String payload) {
        this.id = UUID.randomUUID();
        this.eventType = type;
        this.topic = topic;
        this.aggregateId = aggregateId;
        this.payload = payload;
    }

    public UUID getId() {
        return id;
    }

    public String getTopic() {
        return topic;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public String getPayload() {
        return payload;
    }

    public int getAttempts() {
        return attempts;
    }

    public void markPublished() {
        publishedAt = Instant.now();
    }

    public void incrementAttempts() {
        attempts++;
    }
}
