
package com.revocart.catalogsearch.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_product_models",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_product_model_number",
                        columnNames = "model_number"
                )
        },
        indexes = {
                @Index(name = "idx_model_brand", columnList = "brand_id"),
                @Index(name = "idx_model_category", columnList = "category_id")
        }
)
public class ProductModel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "brand_id", nullable = false)
    private Brand brand;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "model_number", nullable = false, length = 100)
    private String modelNumber;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected ProductModel() {
    }

    public ProductModel(
            Brand brand,
            Category category,
            String name,
            String modelNumber,
            String description
    ) {
        this.brand = brand;
        this.category = category;
        this.name = name;
        this.modelNumber = modelNumber;
        this.description = description;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void updateDetails(
            Brand brand,
            Category category,
            String name,
            String modelNumber,
            String description
    ) {
        this.brand = brand;
        this.category = category;
        this.name = name;
        this.modelNumber = modelNumber;
        this.description = description;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() { return id; }
    public Brand getBrand() { return brand; }
    public Category getCategory() { return category; }
    public String getName() { return name; }
    public String getModelNumber() { return modelNumber; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
