
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import java.time.Instant;

public class RefurbishmentSlaResponse {

    private Long jobId;
    private Long inventoryUnitId;
    private Long usedDeviceIntakeId;
    private String technicianName;
    private String reason;
    private RefurbishmentStatus status;

    private Instant slaStartTime;
    private Instant monitoredAt;

    private long elapsedMinutes;
    private long allowedMinutes;
    private long overdueMinutes;

    private boolean overdue;

    public RefurbishmentSlaResponse() {
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public Long getInventoryUnitId() {
        return inventoryUnitId;
    }

    public void setInventoryUnitId(Long inventoryUnitId) {
        this.inventoryUnitId = inventoryUnitId;
    }

    public Long getUsedDeviceIntakeId() {
        return usedDeviceIntakeId;
    }

    public void setUsedDeviceIntakeId(Long usedDeviceIntakeId) {
        this.usedDeviceIntakeId = usedDeviceIntakeId;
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

    public RefurbishmentStatus getStatus() {
        return status;
    }

    public void setStatus(RefurbishmentStatus status) {
        this.status = status;
    }

    public Instant getSlaStartTime() {
        return slaStartTime;
    }

    public void setSlaStartTime(Instant slaStartTime) {
        this.slaStartTime = slaStartTime;
    }

    public Instant getMonitoredAt() {
        return monitoredAt;
    }

    public void setMonitoredAt(Instant monitoredAt) {
        this.monitoredAt = monitoredAt;
    }

    public long getElapsedMinutes() {
        return elapsedMinutes;
    }

    public void setElapsedMinutes(long elapsedMinutes) {
        this.elapsedMinutes = elapsedMinutes;
    }

    public long getAllowedMinutes() {
        return allowedMinutes;
    }

    public void setAllowedMinutes(long allowedMinutes) {
        this.allowedMinutes = allowedMinutes;
    }

    public long getOverdueMinutes() {
        return overdueMinutes;
    }

    public void setOverdueMinutes(long overdueMinutes) {
        this.overdueMinutes = overdueMinutes;
    }

    public boolean isOverdue() {
        return overdue;
    }

    public void setOverdue(boolean overdue) {
        this.overdue = overdue;
    }
}
