package com.revocart.pricingcheckout.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cart_items", uniqueConstraints = @UniqueConstraint(columnNames = {"cart_id", "product_id"}))
public class CartItem {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "cart_id", nullable = false) private UUID cartId;
    @Column(name = "product_id", nullable = false) private UUID productId;
    @Column(nullable = false) private int quantity;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected CartItem() {}
    public CartItem(UUID cartId, UUID productId, int quantity) {
        this.cartId = cartId; this.productId = productId; this.quantity = quantity; this.updatedAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getCartId() { return cartId; }
    public UUID getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; this.updatedAt = Instant.now(); }
}
