package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "inventory_returns",
        indexes = {
                @Index(name = "idx_return_unit", columnList = "inventory_unit_id"),
                @Index(name = "idx_return_status", columnList = "inspection_status"),
                @Index(name = "idx_return_received", columnList = "received_at")
        }
)
public class InventoryReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventory_unit_id", nullable = false)
    private InventoryUnit inventoryUnit;

    @Column(name = "return_reason", nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_status", nullable = false, length = 30)
    private ReturnInspectionStatus inspectionStatus =
            ReturnInspectionStatus.PENDING;

    @Column(name = "inspection_notes", length = 2000)
    private String inspectionNotes;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "inspected_at")
    private Instant inspectedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (receivedAt == null) {
            receivedAt = now;
        }

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public InventoryUnit getInventoryUnit() {
        return inventoryUnit;
    }

    public void setInventoryUnit(InventoryUnit inventoryUnit) {
        this.inventoryUnit = inventoryUnit;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public ReturnInspectionStatus getInspectionStatus() {
        return inspectionStatus;
    }

    public void setInspectionStatus(ReturnInspectionStatus inspectionStatus) {
        this.inspectionStatus = inspectionStatus;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public void setInspectionNotes(String inspectionNotes) {
        this.inspectionNotes = inspectionNotes;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getInspectedAt() {
        return inspectedAt;
    }

    public void setInspectedAt(Instant inspectedAt) {
        this.inspectedAt = inspectedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}