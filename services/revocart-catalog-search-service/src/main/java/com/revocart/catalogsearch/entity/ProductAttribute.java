
package com.revocart.catalogsearch.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_product_attributes",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_model_attribute_name",
                        columnNames = {"model_id", "name"}
                )
        },
        indexes = {
                @Index(name = "idx_attribute_model", columnList = "model_id")
        }
)
public class ProductAttribute {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_id", nullable = false)
    private ProductModel model;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 500)
    private String value;

    @Column(length = 50)
    private String unit;

    @Column(length = 100)
    private String attributeGroup;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected ProductAttribute() {
    }

    public ProductAttribute(
            ProductModel model,
            String name,
            String value,
            String unit,
            String attributeGroup
    ) {
        this.model = model;
        this.name = name;
        this.value = value;
        this.unit = unit;
        this.attributeGroup = attributeGroup;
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
            String name,
            String value,
            String unit,
            String attributeGroup
    ) {
        this.name = name;
        this.value = value;
        this.unit = unit;
        this.attributeGroup = attributeGroup;
    }

    public UUID getId() { return id; }
    public ProductModel getModel() { return model; }
    public UUID getModelId() { return model.getId(); }
    public String getName() { return name; }
    public String getValue() { return value; }
    public String getUnit() { return unit; }
    public String getAttributeGroup() { return attributeGroup; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
