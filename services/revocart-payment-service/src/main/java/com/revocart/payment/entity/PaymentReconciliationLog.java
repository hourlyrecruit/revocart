package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_reconciliation_logs")
public class PaymentReconciliationLog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType;
    @Column(name = "target_id", nullable = false)
    private UUID targetId;
    @Column(name = "local_status", nullable = false, length = 40)
    private String localStatus;
    @Column(name = "gateway_status", length = 40)
    private String gatewayStatus;
    @Column(nullable = false)
    private boolean resolved;
    @Column(length = 500)
    private String notes;
    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt = Instant.now();

    protected PaymentReconciliationLog() {
    }

    public PaymentReconciliationLog(String type, UUID id, String local, String remote, boolean resolved, String notes) {
        this.targetType = type;
        this.targetId = id;
        this.localStatus = local;
        this.gatewayStatus = remote;
        this.resolved = resolved;
        this.notes = notes;
    }
}
