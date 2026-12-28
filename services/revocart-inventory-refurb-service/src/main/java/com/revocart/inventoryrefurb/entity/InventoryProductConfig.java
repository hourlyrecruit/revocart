package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.CreationTimestamp;

import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_product_configs")
public class InventoryProductConfig implements Persistable<UUID> {

    @Id
    @Column(name = "catalog_product_id", nullable = false)
    private UUID catalogProductId;

    @Column(name = "inventory_model", nullable = false, length = 20)
    private String inventoryModel;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;



    public UUID getCatalogProductId() { return catalogProductId; }
    public void setCatalogProductId(UUID catalogProductId) { this.catalogProductId = catalogProductId; }
    public String getInventoryModel() { return inventoryModel; }
    public void setInventoryModel(String inventoryModel) { this.inventoryModel = inventoryModel; }
    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int lowStockThreshold) { this.lowStockThreshold = lowStockThreshold; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    @Override
    public UUID getId() {
        return catalogProductId;
    }

    @Override
    public boolean isNew() {
        return createdAt == null;
    }
}
