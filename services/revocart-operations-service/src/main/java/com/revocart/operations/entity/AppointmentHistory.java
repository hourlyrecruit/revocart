package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointment_history")
public class AppointmentHistory {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "appointment_id", nullable = false)
    private UUID appointmentId;

    @Column(name = "event", nullable = false, length = 30)
    private String event;

    @Column(name = "previous_start")
    private Instant previousStart;

    @Column(name = "new_start")
    private Instant newStart;

    @Column(name = "previous_store_id")
    private UUID previousStoreId;

    @Column(name = "new_store_id")
    private UUID newStoreId;

    @Column(name = "reason")
    private String reason;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_role", nullable = false, length = 20)
    private String actorRole;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public AppointmentHistory() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getAppointmentId() { return appointmentId; }
    public void setAppointmentId(UUID appointmentId) { this.appointmentId = appointmentId; }
    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }
    public Instant getPreviousStart() { return previousStart; }
    public void setPreviousStart(Instant previousStart) { this.previousStart = previousStart; }
    public Instant getNewStart() { return newStart; }
    public void setNewStart(Instant newStart) { this.newStart = newStart; }
    public UUID getPreviousStoreId() { return previousStoreId; }
    public void setPreviousStoreId(UUID previousStoreId) { this.previousStoreId = previousStoreId; }
    public UUID getNewStoreId() { return newStoreId; }
    public void setNewStoreId(UUID newStoreId) { this.newStoreId = newStoreId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public UUID getActorId() { return actorId; }
    public void setActorId(UUID actorId) { this.actorId = actorId; }
    public String getActorRole() { return actorRole; }
    public void setActorRole(String actorRole) { this.actorRole = actorRole; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
