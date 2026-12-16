package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.ProductRequest;
import com.revocart.catalogsearch.dto.response.FacetResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductResponse;
import com.revocart.catalogsearch.exception.ApiException;
import com.revocart.catalogsearch.repository.CatalogRepository;
import com.revocart.catalogsearch.service.CatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class CatalogServiceImpl implements CatalogService {

    private final CatalogRepository catalogRepository;

    public CatalogServiceImpl(CatalogRepository catalogRepository) {
        this.catalogRepository = catalogRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listPublic(String query, String category, String brand,
                                                    String productType, String sort, int page, int size) {
        return catalogRepository.list(query, category, brand, productType, "ACTIVE", sort, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listAdmin(String query, String category, String brand,
                                                   String productType, String status, String sort, int page, int size) {
        return catalogRepository.list(query, category, brand, productType, status, sort, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getPublic(UUID id) {
        ProductResponse product = findById(id);
        if (!"ACTIVE".equalsIgnoreCase(product.status())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        return product;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getInternal(UUID id) {
        return findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FacetResponse> categories() {
        return catalogRepository.categories();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FacetResponse> brands() {
        return catalogRepository.brands();
    }

    @Override
    @Transactional
    public ProductResponse create(ProductRequest request) {
        validateRequest(request);
        return catalogRepository.create(request);
    }

    @Override
    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        validateRequest(request);
        findById(id);
        ProductResponse updated = catalogRepository.update(id, request);
        if (updated == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        return catalogRepository.stats();
    }

    private ProductResponse findById(UUID id) {
        ProductResponse product = catalogRepository.findById(id);
        if (product == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product was not found.");
        }
        return product;
    }

    private void validateRequest(ProductRequest request) {
        String type = request.productType() == null ? "" : request.productType().trim().toUpperCase(Locale.ROOT);
        if (!type.equals("NEW") && !type.equals("REFURBISHED")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRODUCT_TYPE",
                    "Only NEW and REFURBISHED products can be sold to customers.");
        }
        if (request.price() == null || request.price().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICE", "Price must be zero or greater.");
        }
    }
}
