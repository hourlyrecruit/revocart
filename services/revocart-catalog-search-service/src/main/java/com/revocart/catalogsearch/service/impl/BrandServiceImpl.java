
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.BrandRequest;
import com.revocart.catalogsearch.dto.response.BrandResponse;
import com.revocart.catalogsearch.entity.Brand;
import com.revocart.catalogsearch.exception.DuplicateResourceException;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;
import com.revocart.catalogsearch.repository.BrandRepository;
import com.revocart.catalogsearch.service.BrandService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class BrandServiceImpl implements BrandService {

    private final BrandRepository brandRepository;

    public BrandServiceImpl(BrandRepository brandRepository) {
        this.brandRepository = brandRepository;
    }

    @Override
    public BrandResponse createBrand(BrandRequest request) {

        String name = request.name().trim();
        String slug = request.slug().trim();

        if (brandRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException(
                    "Brand already exists: " + name
            );
        }

        if (brandRepository.existsBySlugIgnoreCase(slug)) {
            throw new DuplicateResourceException(
                    "Brand slug already exists: " + slug
            );
        }

        Brand brand = new Brand(
                name,
                slug,
                normalize(request.description()),
                normalize(request.logoUrl())
        );

        return toResponse(brandRepository.save(brand));
    }

    @Override
    @Transactional(readOnly = true)
    public BrandResponse getBrandById(UUID brandId) {

        return toResponse(findBrandById(brandId));
    }

    @Override
    @Transactional(readOnly = true)
    public BrandResponse getBrandByName(String name) {

        Brand brand = brandRepository.findByNameIgnoreCase(name.trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Brand not found: " + name
                ));

        return toResponse(brand);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BrandResponse> getAllBrands() {

        return brandRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public BrandResponse updateBrand(
            UUID brandId,
            BrandRequest request
    ) {

        Brand brand = findBrandById(brandId);

        String name = request.name().trim();
        String slug = request.slug().trim();

        brandRepository.findByNameIgnoreCase(name)
                .filter(existing -> !existing.getId().equals(brandId))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Brand name already exists: " + name
                    );
                });

        brandRepository.findBySlugIgnoreCase(slug)
                .filter(existing -> !existing.getId().equals(brandId))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Brand slug already exists: " + slug
                    );
                });

        brand.updateDetails(
                name,
                slug,
                normalize(request.description()),
                normalize(request.logoUrl())
        );

        return toResponse(brandRepository.save(brand));
    }

    @Override
    public void deleteBrand(UUID brandId) {

        Brand brand = findBrandById(brandId);

        brand.deactivate();

        brandRepository.save(brand);
    }
    private Brand findBrandById(UUID brandId) {

        return brandRepository.findById(brandId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Brand not found with ID: " + brandId
                ));
    }

    private String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private BrandResponse toResponse(Brand brand) {

        return new BrandResponse(
                brand.getId(),
                brand.getName(),
                brand.getSlug(),
                brand.getDescription(),
                brand.getLogoUrl(),
                brand.isActive(),
                brand.getCreatedAt(),
                brand.getUpdatedAt()
        );
    }
}
