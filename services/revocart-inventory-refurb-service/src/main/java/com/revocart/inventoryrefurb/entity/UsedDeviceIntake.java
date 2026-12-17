
package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "used_device_intakes",
        indexes = {
                @Index(name = "idx_used_intake_product", columnList = "product_id"),
                @Index(name = "idx_used_intake_location", columnList = "location_id"),
                @Index(name = "idx_used_intake_status", columnList = "intake_status")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_used_intake_serial",
                        columnNames = "serial_number"
                ),
                @UniqueConstraint(
                        name = "uk_used_intake_imei",
                        columnNames = "imei"
                )
        }
)
public class UsedDeviceIntake {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "sku", nullable = false, length = 100)
    private String sku;

    @Column(name = "location_id", nullable = false)
    private Long locationId;

    @Column(name = "serial_number", length = 150)
    private String serialNumber;

    @Column(name = "imei", length = 20)
    private String imei;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private UsedDeviceSourceType sourceType;

    @Column(name = "source_reference", length = 150)
    private String sourceReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_condition", nullable = false, length = 30)
    private UsedDeviceCondition deviceCondition = UsedDeviceCondition.UNKNOWN;

    @Enumerated(EnumType.STRING)
    @Column(name = "intake_status", nullable = false, length = 40)
    private UsedDeviceIntakeStatus intakeStatus =
            UsedDeviceIntakeStatus.RECEIVED;

    @Column(name = "inspection_notes", length = 2000)
    private String inspectionNotes;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "inspected_at")
    private Instant inspectedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public UsedDeviceIntake() {
    }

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

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public Long getLocationId() {
        return locationId;
    }

    public void setLocationId(Long locationId) {
        this.locationId = locationId;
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

    public UsedDeviceSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(UsedDeviceSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getSourceReference() {
        return sourceReference;
    }

    public void setSourceReference(String sourceReference) {
        this.sourceReference = sourceReference;
    }

    public UsedDeviceCondition getDeviceCondition() {
        return deviceCondition;
    }

    public void setDeviceCondition(UsedDeviceCondition deviceCondition) {
        this.deviceCondition = deviceCondition;
    }

    public UsedDeviceIntakeStatus getIntakeStatus() {
        return intakeStatus;
    }

    public void setIntakeStatus(UsedDeviceIntakeStatus intakeStatus) {
        this.intakeStatus = intakeStatus;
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

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
