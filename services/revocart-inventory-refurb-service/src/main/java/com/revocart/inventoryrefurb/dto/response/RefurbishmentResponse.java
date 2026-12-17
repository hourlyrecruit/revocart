
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.RefurbishmentGrade;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;

import java.time.Instant;

public class RefurbishmentResponse {

    private Long id;

    private Long inventoryUnitId;
    private Long usedDeviceIntakeId;

    private String serialNumber;
    private String imei;

    private String sku;
    private Long productId;
    private Long locationId;

    private String reason;
    private String technicianName;

    private RefurbishmentStatus status;
    private RefurbishmentGrade grade;

    private String repairNotes;
    private String inspectionNotes;

    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
    private Instant updatedAt;

    // Refurbishment attempt summary
    private Integer totalAttempts;
    private Integer latestAttemptNumber;
    private RefurbishmentStatus latestAttemptStatus;

    public RefurbishmentResponse() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getSerialNumber() {
        return serialNumber;
    }

    public void setSerialNumber(String serialNumber) {
        this.serialNumber = serialNumber;
    }

    public String getImei() {
        return imei;
    }

    public void setImei(String imei) {
        this.imei = imei;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Long getLocationId() {
        return locationId;
    }

    public void setLocationId(Long locationId) {
        this.locationId = locationId;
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

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    // Attempt summary getters and setters

    public Integer getTotalAttempts() {
        return totalAttempts;
    }

    public void setTotalAttempts(Integer totalAttempts) {
        this.totalAttempts = totalAttempts;
    }

    public Integer getLatestAttemptNumber() {
        return latestAttemptNumber;
    }

    public void setLatestAttemptNumber(Integer latestAttemptNumber) {
        this.latestAttemptNumber = latestAttemptNumber;
    }

    public RefurbishmentStatus getLatestAttemptStatus() {
        return latestAttemptStatus;
    }

    public void setLatestAttemptStatus(
            RefurbishmentStatus latestAttemptStatus) {
        this.latestAttemptStatus = latestAttemptStatus;
    }
}
