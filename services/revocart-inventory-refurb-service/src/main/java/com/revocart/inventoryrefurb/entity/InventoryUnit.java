package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
        name = "inventory_units",
        indexes = {
                @Index(name = "idx_inventory_unit_balance", columnList = "inventory_balance_id"),
                @Index(name = "idx_inventory_unit_status", columnList = "status")
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_inventory_unit_serial",
                        columnNames = "serial_number"
                ),
                @UniqueConstraint(
                        name = "uk_inventory_unit_imei",
                        columnNames = "imei"
                )
        }
)
public class InventoryUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventory_balance_id", nullable = false)
    private InventoryBalance inventoryBalance;

    @Column(name = "serial_number", length = 150)
    private String serialNumber;

    @Column(length = 20)
    private String imei;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StockUnitStatus status = StockUnitStatus.AVAILABLE;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        receivedAt = now;
    }

    public Long getId() {
        return id;
    }

    public InventoryBalance getInventoryBalance() {
        return inventoryBalance;
    }

    public void setInventoryBalance(InventoryBalance inventoryBalance) {
        this.inventoryBalance = inventoryBalance;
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

    public StockUnitStatus getStatus() {
        return status;
    }

    public void setStatus(StockUnitStatus status) {
        this.status = status;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}