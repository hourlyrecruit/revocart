
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.UsedDeviceCondition;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;

import java.time.Instant;

public class UsedDeviceIntakeResponse {

    private Long id;
    private Long productId;
    private String sku;
    private Long locationId;
    private String serialNumber;
    private String imei;
    private UsedDeviceSourceType sourceType;
    private String sourceReference;
    private UsedDeviceCondition deviceCondition;
    private UsedDeviceIntakeStatus intakeStatus;
    private String inspectionNotes;
    private Instant receivedAt;
    private Instant inspectedAt;
    private Instant createdAt;
    private Instant updatedAt;

    public UsedDeviceIntakeResponse(
            Long id,
            Long productId,
            String sku,
            Long locationId,
            String serialNumber,
            String imei,
            UsedDeviceSourceType sourceType,
            String sourceReference,
            UsedDeviceCondition deviceCondition,
            UsedDeviceIntakeStatus intakeStatus,
            String inspectionNotes,
            Instant receivedAt,
            Instant inspectedAt,
            Instant createdAt,
            Instant updatedAt) {

        this.id = id;
        this.productId = productId;
        this.sku = sku;
        this.locationId = locationId;
        this.serialNumber = serialNumber;
        this.imei = imei;
        this.sourceType = sourceType;
        this.sourceReference = sourceReference;
        this.deviceCondition = deviceCondition;
        this.intakeStatus = intakeStatus;
        this.inspectionNotes = inspectionNotes;
        this.receivedAt = receivedAt;
        this.inspectedAt = inspectedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getProductId() {
        return productId;
    }

    public String getSku() {
        return sku;
    }

    public Long getLocationId() {
        return locationId;
    }

    public String getSerialNumber() {
        return serialNumber;
    }

    public String getImei() {
        return imei;
    }

    public UsedDeviceSourceType getSourceType() {
        return sourceType;
    }

    public String getSourceReference() {
        return sourceReference;
    }

    public UsedDeviceCondition getDeviceCondition() {
        return deviceCondition;
    }

    public UsedDeviceIntakeStatus getIntakeStatus() {
        return intakeStatus;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getInspectedAt() {
        return inspectedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
