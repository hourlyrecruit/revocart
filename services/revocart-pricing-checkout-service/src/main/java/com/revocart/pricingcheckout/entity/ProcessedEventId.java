package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.UUID;

@Embeddable
public class ProcessedEventId implements Serializable {
    @Column(name = "event_id") private UUID eventId;
    @Column(name = "consumer_group") private String consumerGroup;
    protected ProcessedEventId() {}
    public ProcessedEventId(UUID eventId, String consumerGroup) { this.eventId = eventId; this.consumerGroup = consumerGroup; }
    @Override public boolean equals(Object other) { return other instanceof ProcessedEventId that && eventId.equals(that.eventId) && consumerGroup.equals(that.consumerGroup); }
    @Override public int hashCode() { return java.util.Objects.hash(eventId, consumerGroup); }
}
