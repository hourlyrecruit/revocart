package com.revocart.payment.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_gateway_webhooks")
public class PaymentGatewayWebhook {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false, length = 32)
    private String provider = "RAZORPAY";
    @Column(name = "gateway_event_id", nullable = false, unique = true, length = 120)
    private String gatewayEventId;
    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;
    @Column(name = "signature_verified", nullable = false)
    private boolean signatureVerified;
    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;
    @Column(name = "processing_status", nullable = false, length = 32)
    private String processingStatus;
    @Column(name = "received_at", nullable = false)
    private Instant receivedAt = Instant.now();

    protected PaymentGatewayWebhook() {
    }

    public PaymentGatewayWebhook(String id, String type, String hash) {
        gatewayEventId = id;
        eventType = type;
        payloadHash = hash;
        signatureVerified = true;
        processingStatus = "RECEIVED";
    }

    public String getGatewayEventId() {
        return gatewayEventId;
    }

    public String getProcessingStatus() {
        return processingStatus;
    }

    public void setProcessingStatus(String s) {
        processingStatus = s;
    }
}
