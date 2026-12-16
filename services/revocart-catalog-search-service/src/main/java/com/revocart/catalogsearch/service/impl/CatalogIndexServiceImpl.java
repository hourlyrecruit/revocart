
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.response.CatalogIndexConsistencyResponse;

import com.revocart.catalogsearch.entity.Brand;
import com.revocart.catalogsearch.entity.CatalogProduct;
import com.revocart.catalogsearch.entity.Category;
import com.revocart.catalogsearch.entity.ProductAttribute;
import com.revocart.catalogsearch.entity.ProductMedia;
import com.revocart.catalogsearch.entity.ProductModel;
import com.revocart.catalogsearch.entity.ProductSearchDocument;
import com.revocart.catalogsearch.entity.PublicationStatus;

import com.revocart.catalogsearch.exception.ResourceNotFoundException;

import com.revocart.catalogsearch.repository.CatalogProductRepository;
import com.revocart.catalogsearch.repository.ProductAttributeRepository;
import com.revocart.catalogsearch.repository.ProductMediaRepository;
import com.revocart.catalogsearch.repository.ProductModelRepository;
import com.revocart.catalogsearch.repository.ProductSearchRepository;

import com.revocart.catalogsearch.service.CatalogIndexService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
public class CatalogIndexServiceImpl implements CatalogIndexService {

    private final CatalogProductRepository productRepository;
    private final ProductSearchRepository searchRepository;
    private final ProductAttributeRepository attributeRepository;
    private final ProductMediaRepository mediaRepository;
    private final ProductModelRepository modelRepository;

    public CatalogIndexServiceImpl(
            CatalogProductRepository productRepository,
            ProductSearchRepository searchRepository,
            ProductAttributeRepository attributeRepository,
            ProductMediaRepository mediaRepository,
            ProductModelRepository modelRepository
    ) {
        this.productRepository = productRepository;
        this.searchRepository = searchRepository;
        this.attributeRepository = attributeRepository;
        this.mediaRepository = mediaRepository;
        this.modelRepository = modelRepository;
    }

    // INDEX A PUBLISHED PRODUCT

    @Override
    public void indexProduct(UUID productId) {

        CatalogProduct product = findProductById(productId);

        if (product.getPublicationStatus() != PublicationStatus.PUBLISHED) {
            searchRepository.deleteById(productId);
            return;
        }

        ProductSearchDocument document = buildSearchDocument(product);

        searchRepository.save(document);
    }

    // UPDATE PRODUCT INDEX

    @Override
    public void updateProductIndex(UUID productId) {

        // Rebuild the document using the latest database state.
        // If the product is no longer published, indexProduct removes it.

        indexProduct(productId);
    }

    // REMOVE PRODUCT FROM INDEX

    @Override
    public void removeProductFromIndex(UUID productId) {

        // Idempotent: deleting a missing document is safe.

        searchRepository.deleteById(productId);
    }

    // REBUILD COMPLETE PRODUCT SEARCH INDEX USING BATCH PROCESSING

    @Override
    public void reindexAllProducts() {

        final int batchSize = 500;
        int pageNumber = 0;

        Set<UUID> publishedProductIds = new HashSet<>();

        Page<CatalogProduct> productPage;

        do {
            Pageable pageable = PageRequest.of(pageNumber, batchSize);

            productPage = productRepository.findByPublicationStatus(
                    PublicationStatus.PUBLISHED,
                    pageable
            );

            List<CatalogProduct> batchProducts = productPage.getContent();

            publishedProductIds.addAll(
                    batchProducts.stream()
                            .map(CatalogProduct::getId)
                            .toList()
            );

            List<ProductSearchDocument> documents =
                    buildSearchDocumentsInBulk(batchProducts);

            if (!documents.isEmpty()) {
                searchRepository.saveAll(documents);
            }
            if (!documents.isEmpty()) {
                searchRepository.saveAll(documents);
            }

            pageNumber++;

        } while (productPage.hasNext());

        // Identify and remove stale Elasticsearch documents in batches.

        List<UUID> staleDocumentIds = new ArrayList<>();

        for (ProductSearchDocument document : searchRepository.findAll()) {

            if (!publishedProductIds.contains(document.getId())) {
                staleDocumentIds.add(document.getId());
            }

            if (staleDocumentIds.size() >= batchSize) {
                searchRepository.deleteAllById(staleDocumentIds);
                staleDocumentIds.clear();
            }
        }

        if (!staleDocumentIds.isEmpty()) {
            searchRepository.deleteAllById(staleDocumentIds);
        }
    }

    // CHECK ELASTICSEARCH INDEX CONSISTENCY

    @Override
    public CatalogIndexConsistencyResponse checkIndexConsistency() {

        List<CatalogProduct> publishedProducts =
                productRepository.findByPublicationStatus(
                        PublicationStatus.PUBLISHED
                );

        Set<UUID> publishedProductIds = publishedProducts.stream()
                .map(CatalogProduct::getId)
                .collect(Collectors.toSet());

        List<ProductSearchDocument> indexedDocuments =
                StreamSupport.stream(
                        searchRepository.findAll().spliterator(),
                        false
                ).toList();

        Map<UUID, ProductSearchDocument> indexedDocumentsById =
                indexedDocuments.stream()
                        .collect(Collectors.toMap(
                                ProductSearchDocument::getId,
                                Function.identity()
                        ));

        Set<UUID> indexedProductIds =
                indexedDocumentsById.keySet();

        List<UUID> missingProductIds = publishedProductIds.stream()
                .filter(id -> !indexedProductIds.contains(id))
                .toList();

        List<UUID> staleProductIds = indexedProductIds.stream()
                .filter(id -> !publishedProductIds.contains(id))
                .toList();

        // Identify documents with outdated product information.
        List<UUID> outdatedProductIds = new ArrayList<>();

        for (CatalogProduct product : publishedProducts) {

            ProductSearchDocument indexedDocument =
                    indexedDocumentsById.get(product.getId());

            if (indexedDocument == null) {
                continue;
            }

            ProductSearchDocument latestDocument =
                    buildSearchDocument(product);

            if (isDocumentOutdated(latestDocument, indexedDocument)) {
                outdatedProductIds.add(product.getId());
            }
        }

        boolean consistent =
                missingProductIds.isEmpty()
                        && staleProductIds.isEmpty()
                        && outdatedProductIds.isEmpty();

        return new CatalogIndexConsistencyResponse(
                publishedProductIds.size(),
                indexedProductIds.size(),
                missingProductIds,
                staleProductIds,
                outdatedProductIds,
                consistent
        );
    }


    // CHECK WHETHER PRODUCT IS INDEXED

    @Override
    public boolean isProductIndexed(UUID productId) {

        return searchRepository.existsById(productId);
    }

    // FIND PRODUCT BY ID

    private CatalogProduct findProductById(UUID productId) {

        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found: " + productId
                ));
    }

    // BUILD ELASTICSEARCH SEARCH DOCUMENT

    private ProductSearchDocument buildSearchDocument(
            CatalogProduct product
    ) {

        ProductModel model = modelRepository.findById(product.getModelId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product model not found: " + product.getModelId()
                ));

        Brand brand = model.getBrand();
        Category category = model.getCategory();

        List<String> attributes =
                attributeRepository.findByModelId(model.getId())
                        .stream()
                        .map(this::formatAttribute)
                        .toList();

        List<String> mediaUrls =
                mediaRepository.findByProduct_IdOrderByDisplayOrderAsc(
                                product.getId()
                        )
                        .stream()
                        .map(ProductMedia::getStorageKey)
                        .toList();

        return new ProductSearchDocument(
                product.getId(),
                product.getTitle(),
                product.getDescription(),
                product.getSku(),
                model.getId(),
                brand.getId(),
                brand.getName(),
                category.getId(),
                category.getName(),
                product.getProductType().name(),
                product.getRefurbishmentGrade(),
                attributes,
                mediaUrls,
                product.getPublishedAt(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    // FORMAT PRODUCT ATTRIBUTES

    private String formatAttribute(ProductAttribute attribute) {

        String value = attribute.getName() + ": " + attribute.getValue();

        if (attribute.getUnit() != null
                && !attribute.getUnit().isBlank()) {

            value += " " + attribute.getUnit();
        }

        return value;
    }

    private List<ProductSearchDocument> buildSearchDocumentsInBulk(
            List<CatalogProduct> products
    ) {

        if (products.isEmpty()) {
            return List.of();
        }

        // Collect unique model IDs and product IDs.
        List<UUID> modelIds = products.stream()
                .map(CatalogProduct::getModelId)
                .distinct()
                .toList();

        List<UUID> productIds = products.stream()
                .map(CatalogProduct::getId)
                .toList();

        // Fetch models with Brand and Category.
        Map<UUID, ProductModel> modelsById =
                modelRepository.findByIdIn(modelIds)
                        .stream()
                        .collect(Collectors.toMap(
                                ProductModel::getId,
                                Function.identity()
                        ));

        // Fetch all attributes in one query.
        Map<UUID, List<ProductAttribute>> attributesByModel =
                attributeRepository.findByModelIdIn(modelIds)
                        .stream()
                        .collect(Collectors.groupingBy(
                                ProductAttribute::getModelId
                        ));

        // Fetch all media in one ordered query.
        Map<UUID, List<ProductMedia>> mediaByProduct =
                mediaRepository.findByProduct_IdInOrderByDisplayOrderAsc(
                                productIds
                        )
                        .stream()
                        .collect(Collectors.groupingBy(
                                ProductMedia::getProductId,
                                HashMap::new,
                                Collectors.toList()
                        ));

        // Build Elasticsearch documents.
        return products.stream()
                .map(product -> {

                    ProductModel model = modelsById.get(product.getModelId());

                    if (model == null) {
                        throw new ResourceNotFoundException(
                                "Product model not found: "
                                        + product.getModelId()
                        );
                    }

                    List<String> attributes =
                            attributesByModel.getOrDefault(
                                            model.getId(),
                                            List.of()
                                    )
                                    .stream()
                                    .map(this::formatAttribute)
                                    .toList();

                    List<String> mediaUrls =
                            mediaByProduct.getOrDefault(
                                            product.getId(),
                                            List.of()
                                    )
                                    .stream()
                                    .map(ProductMedia::getStorageKey)
                                    .toList();

                    Brand brand = model.getBrand();
                    Category category = model.getCategory();

                    return new ProductSearchDocument(
                            product.getId(),
                            product.getTitle(),
                            product.getDescription(),
                            product.getSku(),
                            model.getId(),
                            brand.getId(),
                            brand.getName(),
                            category.getId(),
                            category.getName(),
                            product.getProductType().name(),
                            product.getRefurbishmentGrade(),
                            attributes,
                            mediaUrls,
                            product.getPublishedAt(),
                            product.getCreatedAt(),
                            product.getUpdatedAt()
                    );
                })
                .toList();
    }

    private boolean isDocumentOutdated(
            ProductSearchDocument latest,
            ProductSearchDocument indexed
    ) {

        return !Objects.equals(latest.getTitle(), indexed.getTitle())
                || !Objects.equals(latest.getDescription(), indexed.getDescription())
                || !Objects.equals(latest.getSku(), indexed.getSku())
                || !Objects.equals(latest.getModelId(), indexed.getModelId())
                || !Objects.equals(latest.getBrandId(), indexed.getBrandId())
                || !Objects.equals(latest.getBrandName(), indexed.getBrandName())
                || !Objects.equals(latest.getCategoryId(), indexed.getCategoryId())
                || !Objects.equals(latest.getCategoryName(), indexed.getCategoryName())
                || !Objects.equals(latest.getProductType(), indexed.getProductType())
                || !Objects.equals(latest.getRefurbishmentGrade(), indexed.getRefurbishmentGrade())
                || !Objects.equals(latest.getAttributes(), indexed.getAttributes())
                || !Objects.equals(latest.getMediaUrls(), indexed.getMediaUrls())
                || !Objects.equals(latest.getPublishedAt(), indexed.getPublishedAt())
                || !Objects.equals(latest.getCreatedAt(), indexed.getCreatedAt())
                || !Objects.equals(latest.getUpdatedAt(), indexed.getUpdatedAt());
    }

    @Override
    public void repairIndex() {

        // Get the current consistency report.
        CatalogIndexConsistencyResponse report =
                checkIndexConsistency();

        // Remove stale documents.
        if (!report.staleProductIds().isEmpty()) {

            searchRepository.deleteAllById(
                    report.staleProductIds()
            );
        }

        // Reindex missing products.
        for (UUID productId : report.missingProductIds()) {

            indexProduct(productId);
        }

        // Reindex outdated products.
        for (UUID productId : report.outdatedProductIds()) {

            indexProduct(productId);
        }
    }


}
