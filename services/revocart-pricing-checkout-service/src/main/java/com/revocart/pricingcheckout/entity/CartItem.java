package com.revocart.pricingcheckout.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cart_items")
public class CartItem {
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "cart_id", nullable = false) private UUID cartId;
    @Column(name = "product_id", nullable = false) private UUID productId;
    @Column(name = "sku", nullable = false, length = 64) private String sku;
    @Column(name = "name", nullable = false, length = 200) private String name;
    @Column(name = "brand", nullable = false, length = 100) private String brand;
    @Column(name = "image_url", columnDefinition = "TEXT") private String imageUrl;
    @Column(name = "product_type", nullable = false, length = 20) private String productType;
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2) private BigDecimal unitPrice;
    @Column(name = "currency", nullable = false, length = 3) private String currency;
    @Column(name = "quantity", nullable = false) private int quantity;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "category_id") private UUID categoryId;
    @Column(name = "variant_id") private UUID variantId;
    @Column(name = "hsn_sac", length = 20) private String hsnSac;

    public CartItem() {}
    public UUID getId() { return id; } public void setId(UUID id) { this.id = id; }
    public UUID getCartId() { return cartId; } public void setCartId(UUID v) { this.cartId = v; }
    public UUID getProductId() { return productId; } public void setProductId(UUID v) { this.productId = v; }
    public String getSku() { return sku; } public void setSku(String v) { this.sku = v; }
    public String getName() { return name; } public void setName(String v) { this.name = v; }
    public String getBrand() { return brand; } public void setBrand(String v) { this.brand = v; }
    public String getImageUrl() { return imageUrl; } public void setImageUrl(String v) { this.imageUrl = v; }
    public String getProductType() { return productType; } public void setProductType(String v) { this.productType = v; }
    public BigDecimal getUnitPrice() { return unitPrice; } public void setUnitPrice(BigDecimal v) { this.unitPrice = v; }
    public String getCurrency() { return currency; } public void setCurrency(String v) { this.currency = v; }
    public int getQuantity() { return quantity; } public void setQuantity(int v) { this.quantity = v; }
    public Instant getCreatedAt() { return createdAt; } public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt = v; }
    public UUID getCategoryId() { return categoryId; } public void setCategoryId(UUID v) { this.categoryId = v; }
    public UUID getVariantId() { return variantId; } public void setVariantId(UUID v) { this.variantId = v; }
    public String getHsnSac() { return hsnSac; } public void setHsnSac(String v) { this.hsnSac = v; }
}