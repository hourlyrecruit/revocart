
package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "refurbishment_attempts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_refurb_job_attempt",
                        columnNames = {
                                "refurbishment_job_id",
                                "attempt_number"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_refurb_attempt_job",
                        columnList = "refurbishment_job_id"
                ),
                @Index(
                        name = "idx_refurb_attempt_status",
                        columnList = "status"
                )
        }
)
public class RefurbishmentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "refurbishment_job_id",
            nullable = false
    )
    private RefurbishmentJob refurbishmentJob;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RefurbishmentStatus status = RefurbishmentStatus.PENDING;

    @Column(name = "technician_name", length = 150)
    private String technicianName;

    @Column(length = 1000)
    private String reason;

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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public RefurbishmentAttempt() {
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public RefurbishmentJob getRefurbishmentJob() {
        return refurbishmentJob;
    }

    public void setRefurbishmentJob(RefurbishmentJob refurbishmentJob) {
        this.refurbishmentJob = refurbishmentJob;
    }

    public Integer getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(Integer attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public RefurbishmentStatus getStatus() {
        return status;
    }

    public void setStatus(RefurbishmentStatus status) {
        this.status = status;
    }

    public String getTechnicianName() {
        return technicianName;
    }

    public void setTechnicianName(String technicianName) {
        this.technicianName = technicianName;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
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
