
package com.revocart.catalogsearch.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_product_media",
        indexes = {
                @Index(name = "idx_product_media_product_id", columnList = "product_id"),
                @Index(name = "idx_product_media_display_order", columnList = "display_order")
        }
)
public class ProductMedia {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private CatalogProduct product;

    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    @Column(name = "media_type", nullable = false)
    private String mediaType;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "alt_text")
    private String altText;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProductMedia() {
    }

    public ProductMedia(
            CatalogProduct product,
            String storageKey,
            String mediaType,
            String fileName,
            String altText,
            Integer displayOrder,
            boolean primary
    ) {
        this.product = product;
        this.storageKey = storageKey;
        this.mediaType = mediaType;
        this.fileName = fileName;
        this.altText = altText;
        this.displayOrder = displayOrder;
        this.primary = primary;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String altText,
            Integer displayOrder,
            boolean primary
    ) {
        this.altText = altText;
        this.displayOrder = displayOrder;
        this.primary = primary;
    }

    public UUID getId() {
        return id;
    }

    public CatalogProduct getProduct() {
        return product;
    }

    public UUID getProductId() {
        return product != null ? product.getId() : null;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getMediaType() {
        return mediaType;
    }

    public String getFileName() {
        return fileName;
    }

    public String getAltText() {
        return altText;
    }

    public Integer getDisplayOrder() {
        return displayOrder;
    }

    public boolean isPrimary() {
        return primary;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
