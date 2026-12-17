package com.revocart.operations.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "selling_requests")
public class SellingRequest {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "request_reference", nullable = false, length = 40, unique = true)
    private String requestReference;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "status", nullable = false, length = 40)
    private String status;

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

    @Column(name = "imei_serial", length = 80)
    private String imeiSerial;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "condition_checklist", nullable = false, columnDefinition = "jsonb")
    private String conditionChecklist;

    @Column(name = "accessories")
    private String accessories;

    @Column(name = "customer_notes")
    private String customerNotes;

    @Column(name = "visit_type", nullable = false, length = 20)
    private String visitType;

    @Column(name = "preferred_store_id")
    private UUID preferredStoreId;

    @Column(name = "preferred_date", nullable = false)
    private LocalDate preferredDate;

    @Column(name = "preferred_start", nullable = false)
    private Instant preferredStart;

    @Column(name = "preferred_end")
    private Instant preferredEnd;

    @Column(name = "address_line1", length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "pincode", length = 20)
    private String pincode;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 30)
    private String customerPhone;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(name = "customer_visible_message")
    private String customerVisibleMessage;

    @Column(name = "internal_notes")
    private String internalNotes;

    @Column(name = "offer_amount")
    private BigDecimal offerAmount;

    @Column(name = "offer_currency", nullable = false, length = 3)
    private String offerCurrency;

    @Column(name = "offer_notes")
    private String offerNotes;

    @Column(name = "offer_made_at")
    private Instant offerMadeAt;

    @Column(name = "offer_made_by")
    private UUID offerMadeBy;

    @Column(name = "offer_version", nullable = false)
    private Integer offerVersion;

    @Column(name = "customer_decision", length = 20)
    private String customerDecision;

    @Column(name = "customer_decision_at")
    private Instant customerDecisionAt;

    @Column(name = "customer_decision_note")
    private String customerDecisionNote;

    @Column(name = "inspection_started_at")
    private Instant inspectionStartedAt;

    @Column(name = "inspection_completed_at")
    private Instant inspectionCompletedAt;

    @Column(name = "inspected_by")
    private UUID inspectedBy;

    @Column(name = "inspection_result", length = 20)
    private String inspectionResult;

    @Column(name = "inspection_findings")
    private String inspectionFindings;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "inspection_tests", columnDefinition = "jsonb")
    private String inspectionTests;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "inspection_photos", columnDefinition = "jsonb")
    private String inspectionPhotos;

    @Column(name = "collected_by")
    private UUID collectedBy;

    @Column(name = "collected_at")
    private Instant collectedAt;

    @Column(name = "collection_receipt", length = 80)
    private String collectionReceipt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SellingRequest() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getRequestReference() { return requestReference; }
    public void setRequestReference(String requestReference) { this.requestReference = requestReference; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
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
    public String getImeiSerial() { return imeiSerial; }
    public void setImeiSerial(String imeiSerial) { this.imeiSerial = imeiSerial; }
    public String getConditionChecklist() { return conditionChecklist; }
    public void setConditionChecklist(String conditionChecklist) { this.conditionChecklist = conditionChecklist; }
    public String getAccessories() { return accessories; }
    public void setAccessories(String accessories) { this.accessories = accessories; }
    public String getCustomerNotes() { return customerNotes; }
    public void setCustomerNotes(String customerNotes) { this.customerNotes = customerNotes; }
    public String getVisitType() { return visitType; }
    public void setVisitType(String visitType) { this.visitType = visitType; }
    public UUID getPreferredStoreId() { return preferredStoreId; }
    public void setPreferredStoreId(UUID preferredStoreId) { this.preferredStoreId = preferredStoreId; }
    public LocalDate getPreferredDate() { return preferredDate; }
    public void setPreferredDate(LocalDate preferredDate) { this.preferredDate = preferredDate; }
    public Instant getPreferredStart() { return preferredStart; }
    public void setPreferredStart(Instant preferredStart) { this.preferredStart = preferredStart; }
    public Instant getPreferredEnd() { return preferredEnd; }
    public void setPreferredEnd(Instant preferredEnd) { this.preferredEnd = preferredEnd; }
    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String addressLine1) { this.addressLine1 = addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String addressLine2) { this.addressLine2 = addressLine2; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getPincode() { return pincode; }
    public void setPincode(String pincode) { this.pincode = pincode; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }
    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String customerEmail) { this.customerEmail = customerEmail; }
    public String getCustomerVisibleMessage() { return customerVisibleMessage; }
    public void setCustomerVisibleMessage(String customerVisibleMessage) { this.customerVisibleMessage = customerVisibleMessage; }
    public String getInternalNotes() { return internalNotes; }
    public void setInternalNotes(String internalNotes) { this.internalNotes = internalNotes; }
    public BigDecimal getOfferAmount() { return offerAmount; }
    public void setOfferAmount(BigDecimal offerAmount) { this.offerAmount = offerAmount; }
    public String getOfferCurrency() { return offerCurrency; }
    public void setOfferCurrency(String offerCurrency) { this.offerCurrency = offerCurrency; }
    public String getOfferNotes() { return offerNotes; }
    public void setOfferNotes(String offerNotes) { this.offerNotes = offerNotes; }
    public Instant getOfferMadeAt() { return offerMadeAt; }
    public void setOfferMadeAt(Instant offerMadeAt) { this.offerMadeAt = offerMadeAt; }
    public UUID getOfferMadeBy() { return offerMadeBy; }
    public void setOfferMadeBy(UUID offerMadeBy) { this.offerMadeBy = offerMadeBy; }
    public Integer getOfferVersion() { return offerVersion; }
    public void setOfferVersion(Integer offerVersion) { this.offerVersion = offerVersion; }
    public String getCustomerDecision() { return customerDecision; }
    public void setCustomerDecision(String customerDecision) { this.customerDecision = customerDecision; }
    public Instant getCustomerDecisionAt() { return customerDecisionAt; }
    public void setCustomerDecisionAt(Instant customerDecisionAt) { this.customerDecisionAt = customerDecisionAt; }
    public String getCustomerDecisionNote() { return customerDecisionNote; }
    public void setCustomerDecisionNote(String customerDecisionNote) { this.customerDecisionNote = customerDecisionNote; }
    public Instant getInspectionStartedAt() { return inspectionStartedAt; }
    public void setInspectionStartedAt(Instant inspectionStartedAt) { this.inspectionStartedAt = inspectionStartedAt; }
    public Instant getInspectionCompletedAt() { return inspectionCompletedAt; }
    public void setInspectionCompletedAt(Instant inspectionCompletedAt) { this.inspectionCompletedAt = inspectionCompletedAt; }
    public UUID getInspectedBy() { return inspectedBy; }
    public void setInspectedBy(UUID inspectedBy) { this.inspectedBy = inspectedBy; }
    public String getInspectionResult() { return inspectionResult; }
    public void setInspectionResult(String inspectionResult) { this.inspectionResult = inspectionResult; }
    public String getInspectionFindings() { return inspectionFindings; }
    public void setInspectionFindings(String inspectionFindings) { this.inspectionFindings = inspectionFindings; }
    public String getInspectionTests() { return inspectionTests; }
    public void setInspectionTests(String inspectionTests) { this.inspectionTests = inspectionTests; }
    public String getInspectionPhotos() { return inspectionPhotos; }
    public void setInspectionPhotos(String inspectionPhotos) { this.inspectionPhotos = inspectionPhotos; }
    public UUID getCollectedBy() { return collectedBy; }
    public void setCollectedBy(UUID collectedBy) { this.collectedBy = collectedBy; }
    public Instant getCollectedAt() { return collectedAt; }
    public void setCollectedAt(Instant collectedAt) { this.collectedAt = collectedAt; }
    public String getCollectionReceipt() { return collectionReceipt; }
    public void setCollectionReceipt(String collectionReceipt) { this.collectionReceipt = collectionReceipt; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
