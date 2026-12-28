package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "inventory_devices")
public class InventoryDevice implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "unit_code", nullable = false, unique = true, length = 40)
    private String unitCode;

    @Column(name = "source_type", nullable = false, length = 30)
    private String sourceType;

    @Column(name = "supplier_receipt_id")
    private UUID supplierReceiptId;

    @Column(name = "selling_request_id", unique = true)
    private UUID sellingRequestId;

    @Column(name = "selling_request_reference", length = 40)
    private String sellingRequestReference;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "customer_name", length = 150)
    private String customerName;

    @Column(name = "customer_phone", length = 30)
    private String customerPhone;

    @Column(name = "customer_city", length = 100)
    private String customerCity;

    @Column(name = "customer_state", length = 100)
    private String customerState;

    @Column(name = "catalog_product_id")
    private UUID catalogProductId;

    @Column(name = "sku", length = 64)
    private String sku;

    @Column(name = "device_category", nullable = false, length = 50)
    private String deviceCategory;

    @Column(name = "brand", nullable = false, length = 100)
    private String brand;

    @Column(name = "model", nullable = false, length = 120)
    private String model;

    @Column(name = "variant", length = 100)
    private String variant;

    @Column(name = "storage", length = 50)
    private String storage;

    @Column(name = "purchase_year")
    private Integer purchaseYear;

    @Column(name = "imei", length = 40)
    private String imei;

    @Column(name = "serial_number", length = 100)
    private String serialNumber;

    @Column(name = "acquisition_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal acquisitionCost = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "condition_grade", nullable = false, length = 20)
    private String conditionGrade = "USED";

    @Column(name = "inspection_result", length = 30)
    private String inspectionResult;

    @Column(name = "inspection_findings")
    private String inspectionFindings;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "inspection_tests")
    private Map<String, Object> inspectionTests;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "condition_checklist", nullable = false)
    private Map<String, Object> conditionChecklist = new java.util.LinkedHashMap<>();

    @Column(name = "quality_status", nullable = false, length = 20)
    private String qualityStatus = "PENDING";

    @Column(name = "refurbishment_status", nullable = false, length = 25)
    private String refurbishmentStatus = "NOT_REQUIRED";

    @Column(name = "status", nullable = false, length = 30)
    private String status = "INTAKE_PENDING";

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "notes")
    private String notes;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    @Column(name = "reserved_by_reservation_id")
    private UUID reservedByReservationId;

    @Column(name = "reserved_at")
    private Instant reservedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (conditionChecklist == null) {
            conditionChecklist = new java.util.LinkedHashMap<>();
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getUnitCode() { return unitCode; }
    public void setUnitCode(String unitCode) { this.unitCode = unitCode; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public UUID getSupplierReceiptId() { return supplierReceiptId; }
    public void setSupplierReceiptId(UUID supplierReceiptId) { this.supplierReceiptId = supplierReceiptId; }
    public UUID getSellingRequestId() { return sellingRequestId; }
    public void setSellingRequestId(UUID sellingRequestId) { this.sellingRequestId = sellingRequestId; }
    public String getSellingRequestReference() { return sellingRequestReference; }
    public void setSellingRequestReference(String sellingRequestReference) { this.sellingRequestReference = sellingRequestReference; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }
    public String getCustomerCity() { return customerCity; }
    public void setCustomerCity(String customerCity) { this.customerCity = customerCity; }
    public String getCustomerState() { return customerState; }
    public void setCustomerState(String customerState) { this.customerState = customerState; }
    public UUID getCatalogProductId() { return catalogProductId; }
    public void setCatalogProductId(UUID catalogProductId) { this.catalogProductId = catalogProductId; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getDeviceCategory() { return deviceCategory; }
    public void setDeviceCategory(String deviceCategory) { this.deviceCategory = deviceCategory; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getVariant() { return variant; }
    public void setVariant(String variant) { this.variant = variant; }
    public String getStorage() { return storage; }
    public void setStorage(String storage) { this.storage = storage; }
    public Integer getPurchaseYear() { return purchaseYear; }
    public void setPurchaseYear(Integer purchaseYear) { this.purchaseYear = purchaseYear; }
    public String getImei() { return imei; }
    public void setImei(String imei) { this.imei = imei; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public BigDecimal getAcquisitionCost() { return acquisitionCost; }
    public void setAcquisitionCost(BigDecimal acquisitionCost) { this.acquisitionCost = acquisitionCost; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getConditionGrade() { return conditionGrade; }
    public void setConditionGrade(String conditionGrade) { this.conditionGrade = conditionGrade; }
    public String getInspectionResult() { return inspectionResult; }
    public void setInspectionResult(String inspectionResult) { this.inspectionResult = inspectionResult; }
    public String getInspectionFindings() { return inspectionFindings; }
    public void setInspectionFindings(String inspectionFindings) { this.inspectionFindings = inspectionFindings; }
    public Map<String, Object> getInspectionTests() { return inspectionTests; }
    public void setInspectionTests(Map<String, Object> inspectionTests) { this.inspectionTests = inspectionTests; }
    public Map<String, Object> getConditionChecklist() { return conditionChecklist; }
    public void setConditionChecklist(Map<String, Object> conditionChecklist) { this.conditionChecklist = conditionChecklist; }
    public String getQualityStatus() { return qualityStatus; }
    public void setQualityStatus(String qualityStatus) { this.qualityStatus = qualityStatus; }
    public String getRefurbishmentStatus() { return refurbishmentStatus; }
    public void setRefurbishmentStatus(String refurbishmentStatus) { this.refurbishmentStatus = refurbishmentStatus; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public UUID getWarehouseId() { return warehouseId; }
    public void setWarehouseId(UUID warehouseId) { this.warehouseId = warehouseId; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public UUID getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public UUID getReservedByReservationId() { return reservedByReservationId; }
    public void setReservedByReservationId(UUID reservedByReservationId) { this.reservedByReservationId = reservedByReservationId; }
    public Instant getReservedAt() { return reservedAt; }
    public void setReservedAt(Instant reservedAt) { this.reservedAt = reservedAt; }

    @Override
    public boolean isNew() {
        return createdAt == null;
    }
}
