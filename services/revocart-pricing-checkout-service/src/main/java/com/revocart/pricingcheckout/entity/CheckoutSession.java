package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "checkout_sessions", uniqueConstraints = @UniqueConstraint(columnNames = {"buyer_id", "idempotency_key"}))
public class CheckoutSession {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(name = "cart_id", nullable = false) private UUID cartId;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "request_fingerprint", nullable = false, length = 64) private String requestFingerprint;
    @Column(nullable = false, length = 32) private String status;
    @Column(name = "reservation_id") private UUID reservationId;
    @Column(name = "order_id") private UUID orderId;
    @Column(name = "payment_intent_id") private UUID paymentIntentId;
    @Column(name = "gateway_order_ref", length = 160) private String gatewayOrderRef;
    @Column(nullable = false, length = 3) private String currency;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal subtotal;
    @Column(name = "discount_total", nullable = false, precision = 12, scale = 2) private BigDecimal discountTotal;
    @Column(name = "tax_total", nullable = false, precision = 12, scale = 2) private BigDecimal taxTotal;
    @Column(name = "shipping_fee", nullable = false, precision = 12, scale = 2) private BigDecimal shippingFee;
    @Column(name = "grand_total", nullable = false, precision = 12, scale = 2) private BigDecimal grandTotal;
    @Column(name = "coupon_code", length = 64) private String couponCode;
    @Column(name = "expires_at") private Instant expiresAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected CheckoutSession() {}
    public CheckoutSession(UUID buyerId, UUID cartId, String key, String fingerprint, String currency,
                          BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal shipping,
                          BigDecimal total, String couponCode) {
        this.buyerId = buyerId; this.cartId = cartId; this.idempotencyKey = key; this.requestFingerprint = fingerprint;
        this.status = "RESERVING_INVENTORY"; this.currency = currency; this.subtotal = subtotal;
        this.discountTotal = discount; this.taxTotal = tax; this.shippingFee = shipping; this.grandTotal = total;
        this.couponCode = couponCode; this.createdAt = Instant.now(); this.updatedAt = this.createdAt;
    }
    public UUID getId() { return id; }
    public UUID getBuyerId() { return buyerId; }
    public UUID getCartId() { return cartId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public String getStatus() { return status; }
    public UUID getReservationId() { return reservationId; }
    public UUID getOrderId() { return orderId; }
    public UUID getPaymentIntentId() { return paymentIntentId; }
    public String getGatewayOrderRef() { return gatewayOrderRef; }
    public String getCurrency() { return currency; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountTotal() { return discountTotal; }
    public BigDecimal getTaxTotal() { return taxTotal; }
    public BigDecimal getShippingFee() { return shippingFee; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public String getCouponCode() { return couponCode; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setReservationId(UUID v) { reservationId = v; touch(); }
    public void setOrderId(UUID v) { orderId = v; touch(); }
    public void setPayment(UUID id, String ref, Instant expiry) {
        paymentIntentId = id; gatewayOrderRef = ref; expiresAt = expiry;
        if (!"COMPLETED".equals(status) && !"FAILED".equals(status)) status = "AWAITING_PAYMENT";
        touch();
    }
    public void setStatus(String status) { this.status = status; touch(); }
    private void touch() { updatedAt = Instant.now(); }
}
