
package com.revocart.catalogsearch.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_product_moderation",
        indexes = {
                @Index(name = "idx_moderation_product", columnList = "product_id"),
                @Index(name = "idx_moderation_moderator", columnList = "moderator_id")
        }
)
public class ProductModeration {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "moderator_id", nullable = false)
    private UUID moderatorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private PublicationStatus decision;

    @Column(name = "moderation_comment", length = 1000)
    private String moderationComment;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "moderated_at", nullable = false)
    private Instant moderatedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ProductModeration() {
    }

    public ProductModeration(
            UUID productId,
            UUID moderatorId,
            PublicationStatus decision,
            String moderationComment,
            String rejectionReason
    ) {
        this.productId = productId;
        this.moderatorId = moderatorId;
        this.decision = decision;
        this.moderationComment = moderationComment;
        this.rejectionReason = rejectionReason;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        moderatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public UUID getModeratorId() { return moderatorId; }
    public PublicationStatus getDecision() { return decision; }
    public String getModerationComment() { return moderationComment; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getModeratedAt() { return moderatedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
