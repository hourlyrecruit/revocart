
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.entity.ProductMedia;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;
import com.revocart.catalogsearch.repository.CatalogProductRepository;
import com.revocart.catalogsearch.repository.ProductMediaRepository;
import com.revocart.catalogsearch.service.ProductMediaService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class ProductMediaServiceImpl implements ProductMediaService {

    private final ProductMediaRepository mediaRepository;
    private final CatalogProductRepository productRepository;

    public ProductMediaServiceImpl(
            ProductMediaRepository mediaRepository,
            CatalogProductRepository productRepository
    ) {
        this.mediaRepository = mediaRepository;
        this.productRepository = productRepository;
    }

    // ADD PRODUCT MEDIA
    @Override
    public ProductMediaResponse addProductMedia(
            UUID productId,
            ProductMediaRequest request
    ) {
        CatalogProduct product = findProductById(productId);

        if (request.primary()) {
            clearPrimaryMedia(productId);
        }

        ProductMedia media = new ProductMedia(
                product,
                request.storageKey(),
                request.mediaType(),
                request.fileName(),
                request.altText(),
                request.displayOrder(),
                request.primary()
        );

        return toResponse(mediaRepository.save(media));
    }

    // GET MEDIA BY ID
    @Override
    @Transactional(readOnly = true)
    public ProductMediaResponse getMediaById(UUID mediaId) {
        return toResponse(findMediaById(mediaId));
    }

    // GET MEDIA BY PRODUCT ID
    @Override
    @Transactional(readOnly = true)
    public List<ProductMediaResponse> getMediaByProductId(
            UUID productId
    ) {
        findProductById(productId);

        return mediaRepository
                .findByProduct_IdOrderByDisplayOrderAsc(productId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // UPDATE PRODUCT MEDIA
    @Override
    public ProductMediaResponse updateProductMedia(
            UUID mediaId,
            ProductMediaRequest request
    ) {
        ProductMedia media = findMediaById(mediaId);

        if (request.primary()) {
            clearPrimaryMedia(media.getProductId());
        }

        media.updateDetails(
                request.altText(),
                request.displayOrder(),
                request.primary()
        );

        return toResponse(mediaRepository.save(media));
    }

    // SET PRIMARY MEDIA
    @Override
    public ProductMediaResponse setPrimaryMedia(UUID mediaId) {
        ProductMedia media = findMediaById(mediaId);

        clearPrimaryMedia(media.getProductId());

        media.updateDetails(
                media.getAltText(),
                media.getDisplayOrder(),
                true
        );

        return toResponse(mediaRepository.save(media));
    }

    // DELETE PRODUCT MEDIA
    @Override
    public void deleteProductMedia(UUID mediaId) {
        ProductMedia media = findMediaById(mediaId);
        mediaRepository.delete(media);
    }

    // REORDER PRODUCT MEDIA
    @Override
    public List<ProductMediaResponse> reorderProductMedia(
            UUID productId,
            List<UUID> mediaIds
    ) {
        findProductById(productId);

        if (mediaIds == null || mediaIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "Media ID list cannot be empty"
            );
        }

        Set<UUID> uniqueIds = new HashSet<>(mediaIds);

        if (uniqueIds.size() != mediaIds.size()) {
            throw new IllegalArgumentException(
                    "Duplicate media IDs are not allowed"
            );
        }

        List<ProductMedia> existingMedia =
                mediaRepository.findByProduct_IdOrderByDisplayOrderAsc(
                        productId
                );

        if (existingMedia.size() != mediaIds.size()) {
            throw new IllegalArgumentException(
                    "Media ID list must contain every media item "
                            + "belonging to the product"
            );
        }

        Map<UUID, ProductMedia> mediaMap =
                existingMedia.stream()
                        .collect(Collectors.toMap(
                                ProductMedia::getId,
                                media -> media
                        ));

        if (!mediaMap.keySet().equals(uniqueIds)) {
            throw new IllegalArgumentException(
                    "One or more media IDs do not belong to this product"
            );
        }

        for (int index = 0; index < mediaIds.size(); index++) {
            ProductMedia media = mediaMap.get(mediaIds.get(index));

            media.updateDetails(
                    media.getAltText(),
                    index,
                    media.isPrimary()
            );
        }

        mediaRepository.saveAll(existingMedia);

        return mediaRepository
                .findByProduct_IdOrderByDisplayOrderAsc(productId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // CLEAR EXISTING PRIMARY MEDIA
    private void clearPrimaryMedia(UUID productId) {
        List<ProductMedia> existingMedia =
                mediaRepository.findByProduct_IdOrderByDisplayOrderAsc(
                        productId
                );

        existingMedia.stream()
                .filter(ProductMedia::isPrimary)
                .forEach(media ->
                        media.updateDetails(
                                media.getAltText(),
                                media.getDisplayOrder(),
                                false
                        )
                );

        mediaRepository.saveAll(existingMedia);
    }

    // FIND MEDIA BY ID
    private ProductMedia findMediaById(UUID mediaId) {
        return mediaRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product media not found: " + mediaId
                ));
    }

    // FIND PRODUCT BY ID
    private CatalogProduct findProductById(UUID productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found: " + productId
                ));
    }

    // ENTITY TO RESPONSE DTO
    private ProductMediaResponse toResponse(ProductMedia media) {
        return new ProductMediaResponse(
                media.getId(),
                media.getProductId(),
                media.getStorageKey(),
                media.getMediaType(),
                media.getFileName(),
                media.getAltText(),
                media.getDisplayOrder(),
                media.isPrimary(),
                media.getCreatedAt(),
                media.getUpdatedAt()
        );
    }
}
