
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.RefurbishmentGrade;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import java.time.Instant;

public class RefurbishmentAttemptResponse {

    private Long id;
    private Long refurbishmentJobId;
    private Integer attemptNumber;

    private RefurbishmentStatus status;
    private String technicianName;
    private String reason;
    private RefurbishmentGrade grade;

    private String repairNotes;
    private String inspectionNotes;

    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
    private Instant updatedAt;

    public RefurbishmentAttemptResponse() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRefurbishmentJobId() {
        return refurbishmentJobId;
    }

    public void setRefurbishmentJobId(Long refurbishmentJobId) {
        this.refurbishmentJobId = refurbishmentJobId;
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

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
