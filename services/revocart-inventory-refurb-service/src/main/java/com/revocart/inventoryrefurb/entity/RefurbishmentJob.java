
package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "refurbishment_jobs",
        indexes = {
                @Index(name = "idx_refurb_unit", columnList = "inventory_unit_id"),
                @Index(name = "idx_refurb_intake", columnList = "used_device_intake_id"),
                @Index(name = "idx_refurb_status", columnList = "status"),
                @Index(name = "idx_refurb_created", columnList = "created_at")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_refurb_used_intake",
                        columnNames = "used_device_intake_id"
                )
        }
)
public class RefurbishmentJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Existing inventory refurbishment workflow.
    // Nullable for jobs originating from used-device intake.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_unit_id")
    private InventoryUnit inventoryUnit;

    // New used-device intake workflow.
    // One intake can have at most one refurbishment job.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_device_intake_id")
    private UsedDeviceIntake usedDeviceIntake;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "technician_name", length = 150)
    private String technicianName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RefurbishmentStatus status = RefurbishmentStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private RefurbishmentGrade grade;

    @Column(name = "repair_notes", length = 2000)
    private String repairNotes;

    @Column(name = "inspection_notes", length = 2000)
    private String inspectionNotes;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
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

    public UsedDeviceIntake getUsedDeviceIntake() {
        return usedDeviceIntake;
    }

    public void setUsedDeviceIntake(UsedDeviceIntake usedDeviceIntake) {
        this.usedDeviceIntake = usedDeviceIntake;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getTechnicianName() {
        return technicianName;
    }

    public void setTechnicianName(String technicianName) {
        this.technicianName = technicianName;
    }

    public RefurbishmentStatus getStatus() {
        return status;
    }

    public void setStatus(RefurbishmentStatus status) {
        this.status = status;
    }

    public RefurbishmentGrade getGrade() {
        return grade;
    }

    public void setGrade(RefurbishmentGrade grade) {
        this.grade = grade;
    }

    public String getRepairNotes() {
        return repairNotes;
    }

    public void setRepairNotes(String repairNotes) {
        this.repairNotes = repairNotes;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public void setInspectionNotes(String inspectionNotes) {
        this.inspectionNotes = inspectionNotes;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
