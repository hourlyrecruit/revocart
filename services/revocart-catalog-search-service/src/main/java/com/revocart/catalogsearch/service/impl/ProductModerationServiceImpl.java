
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.ProductModerationRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.dto.response.ProductModerationResponse;

import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.entity.ProductModeration;
import com.revocart.catalogsearch.entity.PublicationStatus;

import com.revocart.catalogsearch.exception.ResourceNotFoundException;

import com.revocart.catalogsearch.repository.CatalogProductRepository;
import com.revocart.catalogsearch.repository.ProductModerationRepository;

import com.revocart.catalogsearch.service.ProductModerationService;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ProductModerationServiceImpl
        implements ProductModerationService {

    private final CatalogProductRepository productRepository;
    private final ProductModerationRepository moderationRepository;

    public ProductModerationServiceImpl(
            CatalogProductRepository productRepository,
            ProductModerationRepository moderationRepository
    ) {
        this.productRepository = productRepository;
        this.moderationRepository = moderationRepository;
    }

    // SUBMIT PRODUCT FOR MODERATION

    @Override
    public ProductDetailResponse submitForModeration(UUID productId) {

        CatalogProduct product = findProductById(productId);

        product.submitForModeration();

        CatalogProduct savedProduct = productRepository.save(product);

        return toProductResponse(savedProduct);
    }

    // GET PRODUCTS PENDING MODERATION

    @Override
    @Transactional(readOnly = true)
    public List<ProductDetailResponse> getPendingModerationProducts() {

        return productRepository.findByPublicationStatus(
                        PublicationStatus.PENDING_MODERATION
                )
                .stream()
                .map(this::toProductResponse)
                .toList();
    }

    // APPROVE PRODUCT

    @Override
    public ProductDetailResponse approveProduct(
            UUID productId,
            ProductModerationRequest request
    ) {

        CatalogProduct product = findProductById(productId);

        UUID moderatorId = getAuthenticatedModeratorId();

        String comment = request == null
                ? null
                : normalize(request.comment());

        product.approveContent();

        CatalogProduct savedProduct = productRepository.save(product);

        ProductModeration audit = new ProductModeration(
                savedProduct.getId(),
                moderatorId,
                PublicationStatus.APPROVED_UNPUBLISHED,
                comment,
                null
        );

        moderationRepository.save(audit);

        return toProductResponse(savedProduct);
    }

    // REJECT PRODUCT

    @Override
    public ProductDetailResponse rejectProduct(
            UUID productId,
            ProductModerationRequest request
    ) {

        if (request == null
                || request.rejectionReason() == null
                || request.rejectionReason().isBlank()) {

            throw new IllegalArgumentException(
                    "Rejection reason is required"
            );
        }

        CatalogProduct product = findProductById(productId);

        UUID moderatorId = getAuthenticatedModeratorId();

        String comment = normalize(request.comment());
        String rejectionReason = request.rejectionReason().trim();

        product.rejectContent();

        CatalogProduct savedProduct = productRepository.save(product);

        ProductModeration audit = new ProductModeration(
                savedProduct.getId(),
                moderatorId,
                PublicationStatus.DRAFT,
                comment,
                rejectionReason
        );

        moderationRepository.save(audit);

        return toProductResponse(savedProduct);
    }

    // GET CURRENT MODERATION STATUS

    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getModerationStatus(UUID productId) {

        CatalogProduct product = findProductById(productId);

        return toProductResponse(product);
    }

    // GET MODERATION AUDIT HISTORY

    @Override
    @Transactional(readOnly = true)
    public List<ProductModerationResponse> getModerationHistory(
            UUID productId
    ) {

        findProductById(productId);

        return moderationRepository
                .findByProductIdOrderByModeratedAtDesc(productId)
                .stream()
                .map(this::toModerationResponse)
                .toList();
    }

    // GET AUTHENTICATED MODERATOR UUID FROM JWT SUBJECT

    private UUID getAuthenticatedModeratorId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equals(authentication.getName())) {

            throw new AccessDeniedException(
                    "Authenticated moderator identity is required"
            );
        }

        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Authenticated JWT subject is not a valid moderator UUID",
                    exception
            );
        }
    }

    // FIND PRODUCT BY ID

    private CatalogProduct findProductById(UUID productId) {

        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found: " + productId
                ));
    }

    // NORMALIZE OPTIONAL COMMENT

    private String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    // MAP PRODUCT RESPONSE

    private ProductDetailResponse toProductResponse(
            CatalogProduct product
    ) {

        return new ProductDetailResponse(
                product.getId(),
                product.getModelId(),
                product.getSku(),
                product.getTitle(),
                product.getProductType(),
                product.getRefurbishmentGrade(),
                product.getPublicationStatus(),
                product.getDescription(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    // MAP MODERATION AUDIT RESPONSE

    private ProductModerationResponse toModerationResponse(
            ProductModeration moderation
    ) {

        return new ProductModerationResponse(
                moderation.getId(),
                moderation.getProductId(),
                moderation.getModeratorId(),
                moderation.getDecision(),
                moderation.getModerationComment(),
                moderation.getRejectionReason(),
                moderation.getModeratedAt(),
                moderation.getCreatedAt()
        );
    }
}
