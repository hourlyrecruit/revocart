package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.ReturnInspectionStatus;

import java.time.Instant;

public class InventoryReturnResponse {

    private Long id;
    private Long inventoryUnitId;
    private String serialNumber;
    private String imei;
    private String reason;
    private ReturnInspectionStatus inspectionStatus;
    private String inspectionNotes;
    private Instant receivedAt;
    private Instant inspectedAt;
    private Instant createdAt;
    private Instant updatedAt;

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

    public void setReceivedAt(Instant receivedAt) {
        this.receivedAt = receivedAt;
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