
package com.revocart.inventoryrefurb.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "inventory_reconciliations",
        indexes = {
                @Index(
                        name = "idx_reconciliation_balance",
                        columnList = "inventory_balance_id"
                ),
                @Index(
                        name = "idx_reconciliation_date",
                        columnList = "reconciled_at"
                )
        }
)
public class InventoryReconciliation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "inventory_balance_id",
            nullable = false
    )
    private InventoryBalance inventoryBalance;

    @Column(name = "system_quantity", nullable = false)
    private Integer systemQuantity;

    @Column(name = "physical_quantity", nullable = false)
    private Integer physicalQuantity;

    @Column(name = "discrepancy", nullable = false)
    private Integer discrepancy;

    @Column(length = 1000)
    private String reason;

    @Column(name = "reconciled_by", length = 150)
    private String reconciledBy;

    @Column(name = "reconciled_at", nullable = false)
    private Instant reconciledAt;

    public InventoryReconciliation() {
    }

    @PrePersist
    protected void onCreate() {
        if (reconciledAt == null) {
            reconciledAt = Instant.now();
        }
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

    public Integer getSystemQuantity() {
        return systemQuantity;
    }

    public void setSystemQuantity(Integer systemQuantity) {
        this.systemQuantity = systemQuantity;
    }

    public Integer getPhysicalQuantity() {
        return physicalQuantity;
    }

    public void setPhysicalQuantity(Integer physicalQuantity) {
        this.physicalQuantity = physicalQuantity;
    }

    public Integer getDiscrepancy() {
        return discrepancy;
    }

    public void setDiscrepancy(Integer discrepancy) {
        this.discrepancy = discrepancy;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getReconciledBy() {
        return reconciledBy;
    }

    public void setReconciledBy(String reconciledBy) {
        this.reconciledBy = reconciledBy;
    }

    public Instant getReconciledAt() {
        return reconciledAt;
    }

    public void setReconciledAt(Instant reconciledAt) {
        this.reconciledAt = reconciledAt;
    }
}
