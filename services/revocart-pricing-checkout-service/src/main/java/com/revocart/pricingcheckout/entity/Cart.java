package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "carts")
public class Cart {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(nullable = false, length = 16) private String status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected Cart() {}
    public Cart(UUID buyerId) { this.buyerId = buyerId; this.status = "ACTIVE"; this.createdAt = Instant.now(); this.updatedAt = this.createdAt; }
    public UUID getId() { return id; }
    public UUID getBuyerId() { return buyerId; }
    public String getStatus() { return status; }
    public void checkedOut() { status = "CHECKED_OUT"; updatedAt = Instant.now(); }
}
