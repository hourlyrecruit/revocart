package com.revocart.orderfulfillment.entity;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="processed_events")
public class ProcessedEvent {
    @Id @Column(name="event_id") private String eventId;
    @Column(name="event_type", nullable=false) private String eventType;
    @Column(name="processed_at", nullable=false) private Instant processedAt;
    public String getEventId(){return eventId;} public void setEventId(String v){eventId=v;}
    public String getEventType(){return eventType;} public void setEventType(String v){eventType=v;}
    public Instant getProcessedAt(){return processedAt;} public void setProcessedAt(Instant v){processedAt=v;}
}
