
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.CreateProductRequest;
import com.revocart.catalogsearch.dto.request.UpdateProductRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;

import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.entity.ProductType;
import com.revocart.catalogsearch.entity.PublicationStatus;

import com.revocart.catalogsearch.event.dto.ProductPublishedEvent;
import com.revocart.catalogsearch.event.dto.ProductUnpublishedEvent;
import com.revocart.catalogsearch.event.dto.ProductUpdatedEvent;
import com.revocart.catalogsearch.event.producer.CatalogEventPublisher;

import com.revocart.catalogsearch.exception.DuplicateResourceException;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;

import com.revocart.catalogsearch.mapper.CatalogProductMapper;

import com.revocart.catalogsearch.repository.CatalogProductRepository;
import com.revocart.catalogsearch.repository.ProductModelRepository;

import com.revocart.catalogsearch.service.CatalogProductService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class CatalogProductServiceImpl implements CatalogProductService {

    private final CatalogProductRepository productRepository;
    private final ProductModelRepository modelRepository;
    private final CatalogProductMapper productMapper;
    private final CatalogEventPublisher eventPublisher;

    public CatalogProductServiceImpl(
            CatalogProductRepository productRepository,
            ProductModelRepository modelRepository,
            CatalogProductMapper productMapper,
            CatalogEventPublisher eventPublisher
    ) {
        this.productRepository = productRepository;
        this.modelRepository = modelRepository;
        this.productMapper = productMapper;
        this.eventPublisher = eventPublisher;
    }

    // CREATE PRODUCT
    @Override
    public ProductDetailResponse createProduct(
            CreateProductRequest request
    ) {

        String sku = request.sku().trim();

        if (productRepository.existsBySku(sku)) {
            throw new DuplicateResourceException(
                    "Product already exists with SKU: " + sku
            );
        }

        modelRepository.findById(request.modelId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product model not found: " + request.modelId()
                ));

        String grade = request.refurbishmentGrade();

        if (request.productType() == ProductType.REFURBISHED
                && (grade == null || grade.isBlank())) {

            throw new IllegalArgumentException(
                    "Refurbishment grade is required for refurbished products"
            );
        }

        if (request.productType() == ProductType.NEW
                && grade != null && !grade.isBlank()) {

            throw new IllegalArgumentException(
                    "Refurbishment grade is not applicable to new products"
            );
        }

        CatalogProduct product = productMapper.toEntity(request);

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // GET PRODUCT BY ID
    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getProductById(UUID productId) {

        return productMapper.toResponse(
                getProductOrThrow(productId)
        );
    }

    // GET PRODUCT BY SKU
    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getProductBySku(String sku) {

        CatalogProduct product = productRepository.findBySku(sku.trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with SKU: " + sku
                ));

        return productMapper.toResponse(product);
    }

    // GET PRODUCTS BY PUBLICATION STATUS
    @Override
    @Transactional(readOnly = true)
    public List<ProductDetailResponse> getProductsByPublicationStatus(
            PublicationStatus publicationStatus
    ) {

        return productRepository.findByPublicationStatus(publicationStatus)
                .stream()
                .map(productMapper::toResponse)
                .toList();
    }

    // GET PRODUCTS BY TYPE
    @Override
    @Transactional(readOnly = true)
    public List<ProductDetailResponse> getProductsByType(
            ProductType productType
    ) {

        return productRepository.findByProductType(productType)
                .stream()
                .map(productMapper::toResponse)
                .toList();
    }

    // UPDATE PRODUCT
    @Override
    public ProductDetailResponse updateProduct(
            UUID productId,
            UpdateProductRequest request
    ) {

        CatalogProduct product = getProductOrThrow(productId);

        validateRefurbishmentGrade(
                product.getProductType(),
                request.refurbishmentGrade()
        );

        product.updateDetails(
                request.title().trim(),
                request.description(),
                request.refurbishmentGrade()
        );

        CatalogProduct savedProduct = productRepository.save(product);

        ProductUpdatedEvent event = new ProductUpdatedEvent(
                UUID.randomUUID(),
                savedProduct.getId(),
                savedProduct.getModelId(),
                savedProduct.getSku(),
                savedProduct.getTitle(),
                savedProduct.getProductType(),
                savedProduct.getRefurbishmentGrade(),
                savedProduct.getDescription(),
                Instant.now()
        );

        eventPublisher.publishProductUpdated(event);

        return productMapper.toResponse(savedProduct);
    }

    // SUBMIT FOR MODERATION
    @Override
    public ProductDetailResponse submitForModeration(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        product.submitForModeration();

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // APPROVE PRODUCT CONTENT
    @Override
    public ProductDetailResponse approveContent(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        product.approveContent();

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // REJECT PRODUCT CONTENT
    @Override
    public ProductDetailResponse rejectContent(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        product.rejectContent();

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // PUBLISH PRODUCT
    @Override
    public ProductDetailResponse publishProduct(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        product.publish();

        CatalogProduct savedProduct = productRepository.save(product);

        ProductPublishedEvent event = new ProductPublishedEvent(
                UUID.randomUUID(),
                savedProduct.getId(),
                savedProduct.getModelId(),
                savedProduct.getSku(),
                savedProduct.getTitle(),
                savedProduct.getProductType(),
                savedProduct.getRefurbishmentGrade(),
                savedProduct.getPublishedAt(),
                Instant.now()
        );

        eventPublisher.publishProductPublished(event);

        return productMapper.toResponse(savedProduct);
    }

    // UNPUBLISH PRODUCT
    @Override
    public ProductDetailResponse unpublishProduct(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        product.unpublish();

        CatalogProduct savedProduct = productRepository.save(product);

        ProductUnpublishedEvent event = new ProductUnpublishedEvent(
                UUID.randomUUID(),
                savedProduct.getId(),
                savedProduct.getSku(),
                "Product unpublished by catalog administrator",
                Instant.now()
        );

        eventPublisher.publishProductUnpublished(event);

        return productMapper.toResponse(savedProduct);
    }

    // ARCHIVE PRODUCT
    @Override
    public ProductDetailResponse archiveProduct(UUID productId) {

        CatalogProduct product = getProductOrThrow(productId);

        boolean wasPublished =
                product.getPublicationStatus() == PublicationStatus.PUBLISHED;

        product.archive();

        CatalogProduct savedProduct = productRepository.save(product);

        if (wasPublished) {

            ProductUnpublishedEvent event = new ProductUnpublishedEvent(
                    UUID.randomUUID(),
                    savedProduct.getId(),
                    savedProduct.getSku(),
                    "Product archived",
                    Instant.now()
            );

            eventPublisher.publishProductUnpublished(event);
        }

        return productMapper.toResponse(savedProduct);
    }

    // VALIDATE REFURBISHMENT GRADE
    private void validateRefurbishmentGrade(
            ProductType productType,
            String grade
    ) {

        if (productType == ProductType.REFURBISHED
                && (grade == null || grade.isBlank())) {

            throw new IllegalArgumentException(
                    "Refurbishment grade is required for refurbished products"
            );
        }

        if (productType == ProductType.NEW
                && grade != null && !grade.isBlank()) {

            throw new IllegalArgumentException(
                    "Refurbishment grade is not applicable to new products"
            );
        }
    }

    // FIND PRODUCT OR THROW EXCEPTION
    private CatalogProduct getProductOrThrow(UUID productId) {

        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with ID: " + productId
                ));
    }
}
