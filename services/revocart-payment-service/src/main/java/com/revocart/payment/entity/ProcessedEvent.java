package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "processed_events", uniqueConstraints = @UniqueConstraint(name = "uk_processed_event_consumer", columnNames = {"event_id", "consumer_group"}))
public class ProcessedEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;
    @Column(name = "consumer_group", nullable = false, length = 120)
    private String consumerGroup;
    @Column(name = "processed_at", nullable = false)
    private Instant processedAt = Instant.now();

    protected ProcessedEvent() {
    }

    public ProcessedEvent(String eventId, String group) {
        this.eventId = eventId;
        this.consumerGroup = group;
    }
}
