package com.revocart.catalogsearch.entity;

import com.revocart.catalogsearch.exception.InvalidStateTransitionException;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_products",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_catalog_products_sku",
                        columnNames = "sku"
                )
        }
)
public class CatalogProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "model_id", nullable = false)
    private UUID modelId;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(nullable = false, length = 255)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 20)
    private ProductType productType;

    @Column(name = "refurbishment_grade", length = 32)
    private String refurbishmentGrade;

    @Enumerated(EnumType.STRING)
    @Column(name = "publication_status", nullable = false, length = 32)
    private PublicationStatus publicationStatus;

    @Column(name = "quality_gate_satisfied", nullable = false)
    private boolean qualityGateSatisfied = false;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CatalogProduct() {
    }

    public CatalogProduct(
            UUID modelId,
            String sku,
            String title,
            ProductType productType,
            String refurbishmentGrade,
            String description
    ) {
        this.modelId = modelId;
        this.sku = sku;
        this.title = title;
        this.productType = productType;
        this.refurbishmentGrade = refurbishmentGrade;
        this.description = description;
        this.publicationStatus = PublicationStatus.DRAFT;
        this.qualityGateSatisfied = false;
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

    // Submit product for moderation
    public void submitForModeration() {
        requireStatus(PublicationStatus.DRAFT);
        this.publicationStatus = PublicationStatus.PENDING_MODERATION;
    }

    // Approve product content
    public void approveContent() {
        requireStatus(PublicationStatus.PENDING_MODERATION);
        this.publicationStatus = PublicationStatus.APPROVED_UNPUBLISHED;
    }

    // Reject product content
    public void rejectContent() {
        requireStatus(PublicationStatus.PENDING_MODERATION);
        this.publicationStatus = PublicationStatus.DRAFT;
    }

    // Mark refurbished product quality approval
    public void markQualityGateSatisfied() {

        if (this.productType != ProductType.REFURBISHED) {
            throw new InvalidStateTransitionException(
                    "Quality gate approval applies only to refurbished products"
            );
        }

        this.qualityGateSatisfied = true;
    }
    public void updateDetails(
            String title,
            String description,
            String refurbishmentGrade
    ) {
        this.title = title;
        this.description = description;
        this.refurbishmentGrade = refurbishmentGrade;
    }

    // Publish approved product
    public void publish() {

        requireStatus(PublicationStatus.APPROVED_UNPUBLISHED);

        if (this.productType == ProductType.REFURBISHED
                && !this.qualityGateSatisfied) {

            throw new InvalidStateTransitionException(
                    "Refurbished product cannot be published before quality approval"
            );
        }

        this.publicationStatus = PublicationStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }

    // Archive product
    public void archive() {

        if (this.publicationStatus != PublicationStatus.PUBLISHED
                && this.publicationStatus != PublicationStatus.APPROVED_UNPUBLISHED) {

            throw new InvalidStateTransitionException(
                    "Only published or approved products can be archived"
            );
        }

        this.publicationStatus = PublicationStatus.ARCHIVED;
    }
    public void unpublish() {

        requireStatus(PublicationStatus.PUBLISHED);

        this.publicationStatus = PublicationStatus.APPROVED_UNPUBLISHED;
    }

    // Validate publication status transition
    private void requireStatus(PublicationStatus expectedStatus) {

        if (this.publicationStatus != expectedStatus) {

            throw new InvalidStateTransitionException(
                    "Invalid publication transition. Expected "
                            + expectedStatus
                            + " but current status is "
                            + this.publicationStatus
            );
        }
    }

    // Getters
    public UUID getId() {
        return id;
    }

    public UUID getModelId() {
        return modelId;
    }

    public String getSku() {
        return sku;
    }

    public String getTitle() {
        return title;
    }

    public ProductType getProductType() {
        return productType;
    }

    public String getRefurbishmentGrade() {
        return refurbishmentGrade;
    }

    public PublicationStatus getPublicationStatus() {
        return publicationStatus;
    }

    public boolean isQualityGateSatisfied() {
        return qualityGateSatisfied;
    }

    public String getDescription() {
        return description;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
