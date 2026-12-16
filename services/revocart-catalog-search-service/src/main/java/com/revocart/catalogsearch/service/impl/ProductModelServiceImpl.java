
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.ProductModelRequest;
import com.revocart.catalogsearch.dto.response.ProductModelResponse;
import com.revocart.catalogsearch.entity.Brand;
import com.revocart.catalogsearch.entity.Category;
import com.revocart.catalogsearch.entity.ProductModel;
import com.revocart.catalogsearch.exception.DuplicateResourceException;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;
import com.revocart.catalogsearch.repository.BrandRepository;
import com.revocart.catalogsearch.repository.CategoryRepository;
import com.revocart.catalogsearch.repository.ProductModelRepository;
import com.revocart.catalogsearch.service.ProductModelService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ProductModelServiceImpl implements ProductModelService {

    private final ProductModelRepository productModelRepository;
    private final BrandRepository brandRepository;
    private final CategoryRepository categoryRepository;

    public ProductModelServiceImpl(
            ProductModelRepository productModelRepository,
            BrandRepository brandRepository,
            CategoryRepository categoryRepository
    ) {
        this.productModelRepository = productModelRepository;
        this.brandRepository = brandRepository;
        this.categoryRepository = categoryRepository;
    }

    // ---------------------------------------------------------
    // CREATE PRODUCT MODEL
    // ---------------------------------------------------------

    @Override
    public ProductModelResponse createProductModel(
            ProductModelRequest request
    ) {

        String modelNumber = request.modelNumber().trim();

        if (productModelRepository.existsByModelNumberIgnoreCase(
                modelNumber
        )) {
            throw new DuplicateResourceException(
                    "Product model number already exists: " + modelNumber
            );
        }

        Brand brand = findBrandById(request.brandId());
        Category category = findCategoryById(request.categoryId());

        validateActiveReferences(brand, category);

        ProductModel productModel = new ProductModel(
                brand,
                category,
                request.name().trim(),
                modelNumber,
                request.description()
        );

        return toResponse(
                productModelRepository.save(productModel)
        );
    }

    // ---------------------------------------------------------
    // GET PRODUCT MODEL BY ID
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public ProductModelResponse getProductModelById(UUID modelId) {

        return toResponse(findModelById(modelId));
    }

    // ---------------------------------------------------------
    // GET PRODUCT MODELS BY BRAND
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ProductModelResponse> getProductModelsByBrand(
            UUID brandId
    ) {

        findBrandById(brandId);

        return productModelRepository.findByBrandId(brandId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // GET PRODUCT MODELS BY CATEGORY
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ProductModelResponse> getProductModelsByCategory(
            UUID categoryId
    ) {

        findCategoryById(categoryId);

        return productModelRepository.findByCategoryId(categoryId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // GET ALL PRODUCT MODELS
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ProductModelResponse> getAllProductModels() {

        return productModelRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // UPDATE PRODUCT MODEL
    // ---------------------------------------------------------

    @Override
    public ProductModelResponse updateProductModel(
            UUID modelId,
            ProductModelRequest request
    ) {

        ProductModel productModel = findModelById(modelId);

        String modelNumber = request.modelNumber().trim();

        productModelRepository.findByModelNumberIgnoreCase(modelNumber)
                .filter(existing ->
                        !existing.getId().equals(modelId)
                )
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Product model number already exists: "
                                    + modelNumber
                    );
                });

        Brand brand = findBrandById(request.brandId());
        Category category = findCategoryById(request.categoryId());

        validateActiveReferences(brand, category);

        productModel.updateDetails(
                brand,
                category,
                request.name().trim(),
                modelNumber,
                request.description()
        );

        return toResponse(
                productModelRepository.save(productModel)
        );
    }

    // ---------------------------------------------------------
    // DELETE PRODUCT MODEL (SOFT DELETE)
    // ---------------------------------------------------------

    @Override
    public void deleteProductModel(UUID modelId) {

        ProductModel productModel = findModelById(modelId);

        productModel.deactivate();

        productModelRepository.save(productModel);
    }

    // ---------------------------------------------------------
    // FIND PRODUCT MODEL BY ID
    // ---------------------------------------------------------

    private ProductModel findModelById(UUID modelId) {

        return productModelRepository.findById(modelId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product model not found: " + modelId
                ));
    }

    // ---------------------------------------------------------
    // FIND BRAND BY ID
    // ---------------------------------------------------------

    private Brand findBrandById(UUID brandId) {

        return brandRepository.findById(brandId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Brand not found: " + brandId
                ));
    }

    // ---------------------------------------------------------
    // FIND CATEGORY BY ID
    // ---------------------------------------------------------

    private Category findCategoryById(UUID categoryId) {

        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found: " + categoryId
                ));
    }

    // ---------------------------------------------------------
    // VALIDATE BRAND AND CATEGORY
    // ---------------------------------------------------------

    private void validateActiveReferences(
            Brand brand,
            Category category
    ) {

        if (!brand.isActive()) {
            throw new IllegalArgumentException(
                    "Brand is inactive"
            );
        }

        if (!category.isActive()) {
            throw new IllegalArgumentException(
                    "Category is inactive"
            );
        }
    }

    // ---------------------------------------------------------
    // ENTITY TO RESPONSE DTO
    // ---------------------------------------------------------

    private ProductModelResponse toResponse(ProductModel model) {

        return new ProductModelResponse(
                model.getId(),
                model.getBrand().getId(),
                model.getBrand().getName(),
                model.getCategory().getId(),
                model.getCategory().getName(),
                model.getName(),
                model.getModelNumber(),
                model.getDescription(),
                model.isActive(),
                model.getCreatedAt(),
                model.getUpdatedAt()
        );
    }
}
