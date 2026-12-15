package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_attempts", uniqueConstraints = @UniqueConstraint(name = "uk_payment_attempt_no", columnNames = {"payment_id", "attempt_no"}))
public class PaymentAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id")
    private PaymentTransaction payment;
    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;
    @Column(name = "gateway_status", length = 40)
    private String gatewayStatus;
    @Column(name = "error_code", length = 100)
    private String errorCode;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PaymentAttempt() {
    }

    public PaymentAttempt(PaymentTransaction p, int n, String status, String error) {
        payment = p;
        attemptNo = n;
        gatewayStatus = status;
        errorCode = error;
    }
}
