package com.revocart.orderfulfillment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_shipments")
public class OrderShipment {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "shipment_reference", nullable = false, unique = true, length = 50)
    private String shipmentReference;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "store_id")
    private UUID storeId;

    @Column(name = "fulfillment_type", nullable = false, length = 20)
    private String fulfillmentType;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "courier_provider", length = 100)
    private String courierProvider;

    @Column(name = "tracking_number", length = 120)
    private String trackingNumber;

    @Column(name = "shipping_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingFee;

    @Column(name = "subsidy_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal subsidyAmount;

    @Column(name = "tracking_url")
    private String trackingUrl;

    @Column(name = "manual_tracking_note")
    private String manualTrackingNote;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public OrderShipment() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getShipmentReference() { return shipmentReference; }
    public void setShipmentReference(String shipmentReference) { this.shipmentReference = shipmentReference; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public UUID getStoreId() { return storeId; }
    public void setStoreId(UUID storeId) { this.storeId = storeId; }
    public String getFulfillmentType() { return fulfillmentType; }
    public void setFulfillmentType(String fulfillmentType) { this.fulfillmentType = fulfillmentType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCourierProvider() { return courierProvider; }
    public void setCourierProvider(String courierProvider) { this.courierProvider = courierProvider; }
    public String getTrackingNumber() { return trackingNumber; }
    public void setTrackingNumber(String trackingNumber) { this.trackingNumber = trackingNumber; }
    public BigDecimal getShippingFee() { return shippingFee; }
    public void setShippingFee(BigDecimal shippingFee) { this.shippingFee = shippingFee; }
    public BigDecimal getSubsidyAmount() { return subsidyAmount; }
    public void setSubsidyAmount(BigDecimal subsidyAmount) { this.subsidyAmount = subsidyAmount; }
    public String getTrackingUrl() { return trackingUrl; }
    public void setTrackingUrl(String trackingUrl) { this.trackingUrl = trackingUrl; }
    public String getManualTrackingNote() { return manualTrackingNote; }
    public void setManualTrackingNote(String manualTrackingNote) { this.manualTrackingNote = manualTrackingNote; }
    public Instant getShippedAt() { return shippedAt; }
    public void setShippedAt(Instant shippedAt) { this.shippedAt = shippedAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
