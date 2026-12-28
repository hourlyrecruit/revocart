package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_reservation_items")
public class InventoryReservationItem implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "reservation_id", nullable = false)
    private UUID reservationId;

    @Column(name = "line_type", nullable = false, length = 20)
    private String lineType;

    @Column(name = "catalog_product_id", nullable = false)
    private UUID catalogProductId;

    @Column(name = "inventory_device_id")
    private UUID inventoryDeviceId;

    @Column(name = "stock_item_id")
    private UUID stockItemId;

    @Column(name = "warehouse_id")
    private UUID warehouseId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getReservationId() { return reservationId; }
    public void setReservationId(UUID reservationId) { this.reservationId = reservationId; }
    public String getLineType() { return lineType; }
    public void setLineType(String lineType) { this.lineType = lineType; }
    public UUID getCatalogProductId() { return catalogProductId; }
    public void setCatalogProductId(UUID catalogProductId) { this.catalogProductId = catalogProductId; }
    public UUID getInventoryDeviceId() { return inventoryDeviceId; }
    public void setInventoryDeviceId(UUID inventoryDeviceId) { this.inventoryDeviceId = inventoryDeviceId; }
    public UUID getStockItemId() { return stockItemId; }
    public void setStockItemId(UUID stockItemId) { this.stockItemId = stockItemId; }
    public UUID getWarehouseId() { return warehouseId; }
    public void setWarehouseId(UUID warehouseId) { this.warehouseId = warehouseId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    @Override
    public boolean isNew() {
        return createdAt == null;
    }
}
