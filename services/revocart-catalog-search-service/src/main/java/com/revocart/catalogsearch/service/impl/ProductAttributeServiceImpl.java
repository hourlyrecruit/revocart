
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.ProductAttributeRequest;
import com.revocart.catalogsearch.dto.response.ProductAttributeResponse;
import com.revocart.catalogsearch.entity.ProductAttribute;
import com.revocart.catalogsearch.entity.ProductModel;
import com.revocart.catalogsearch.exception.DuplicateResourceException;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;
import com.revocart.catalogsearch.repository.ProductAttributeRepository;
import com.revocart.catalogsearch.repository.ProductModelRepository;
import com.revocart.catalogsearch.service.ProductAttributeService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ProductAttributeServiceImpl implements ProductAttributeService {

    private final ProductAttributeRepository attributeRepository;
    private final ProductModelRepository modelRepository;

    public ProductAttributeServiceImpl(
            ProductAttributeRepository attributeRepository,
            ProductModelRepository modelRepository
    ) {
        this.attributeRepository = attributeRepository;
        this.modelRepository = modelRepository;
    }

    // ---------------------------------------------------------
    // CREATE ATTRIBUTE
    // ---------------------------------------------------------

    @Override
    public ProductAttributeResponse createAttribute(
            ProductAttributeRequest request
    ) {

        ProductModel model = findModelById(request.modelId());

        if (attributeRepository.existsByModelIdAndNameIgnoreCase(
                request.modelId(),
                request.name().trim()
        )) {
            throw new DuplicateResourceException(
                    "Attribute already exists: " + request.name()
            );
        }

        ProductAttribute attribute = new ProductAttribute(
                model,
                request.name().trim(),
                request.value().trim(),
                request.unit(),
                request.attributeGroup()
        );

        return toResponse(attributeRepository.save(attribute));
    }

    // ---------------------------------------------------------
    // GET ATTRIBUTE BY ID
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public ProductAttributeResponse getAttributeById(UUID attributeId) {

        return toResponse(findAttributeById(attributeId));
    }

    // ---------------------------------------------------------
    // GET ALL ATTRIBUTES
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ProductAttributeResponse> getAllAttributes() {

        return attributeRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // GET ATTRIBUTES BY MODEL ID
    // ---------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ProductAttributeResponse> getAttributesByModelId(
            UUID modelId
    ) {

        findModelById(modelId);

        return attributeRepository.findByModelId(modelId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // UPDATE ATTRIBUTE
    // ---------------------------------------------------------

    @Override
    public ProductAttributeResponse updateAttribute(
            UUID attributeId,
            ProductAttributeRequest request
    ) {

        ProductAttribute attribute = findAttributeById(attributeId);

        findModelById(request.modelId());

        attributeRepository.findByModelIdAndNameIgnoreCase(
                        request.modelId(),
                        request.name().trim()
                )
                .filter(existing ->
                        !existing.getId().equals(attributeId)
                )
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Attribute already exists: " + request.name()
                    );
                });

        if (!attribute.getModelId().equals(request.modelId())) {
            throw new IllegalArgumentException(
                    "An attribute cannot be moved to another product model"
            );
        }

        attribute.updateDetails(
                request.name().trim(),
                request.value().trim(),
                request.unit(),
                request.attributeGroup()
        );

        return toResponse(attributeRepository.save(attribute));
    }

    // ---------------------------------------------------------
    // DELETE ATTRIBUTE
    // ---------------------------------------------------------

    @Override
    public void deleteAttribute(UUID attributeId) {

        ProductAttribute attribute = findAttributeById(attributeId);

        attributeRepository.delete(attribute);
    }

    // ---------------------------------------------------------
    // FIND ATTRIBUTE BY ID
    // ---------------------------------------------------------

    private ProductAttribute findAttributeById(UUID attributeId) {

        return attributeRepository.findById(attributeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product attribute not found: " + attributeId
                ));
    }

    // ---------------------------------------------------------
    // FIND PRODUCT MODEL BY ID
    // ---------------------------------------------------------

    private ProductModel findModelById(UUID modelId) {

        return modelRepository.findById(modelId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product model not found: " + modelId
                ));
    }

    // ---------------------------------------------------------
    // ENTITY TO RESPONSE DTO
    // ---------------------------------------------------------

    private ProductAttributeResponse toResponse(
            ProductAttribute attribute
    ) {

        return new ProductAttributeResponse(
                attribute.getId(),
                attribute.getModelId(),
                attribute.getName(),
                attribute.getValue(),
                attribute.getUnit(),
                attribute.getAttributeGroup(),
                attribute.getCreatedAt(),
                attribute.getUpdatedAt()
        );
    }
}
