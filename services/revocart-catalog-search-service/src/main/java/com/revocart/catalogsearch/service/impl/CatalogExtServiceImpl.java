package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.AttributeRequest;
import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.request.RecommendationRuleRequest;
import com.revocart.catalogsearch.dto.request.SearchRequest;
import com.revocart.catalogsearch.dto.request.VariantRequest;
import com.revocart.catalogsearch.dto.response.AttributeResponse;
import com.revocart.catalogsearch.dto.response.PageResponse;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.dto.response.RecommendationRuleResponse;
import com.revocart.catalogsearch.dto.response.SearchProductResponse;
import com.revocart.catalogsearch.dto.response.VariantResponse;
import com.revocart.catalogsearch.repository.CatalogExtRepository;
import com.revocart.catalogsearch.service.CatalogExtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CatalogExtServiceImpl implements CatalogExtService {

    private final CatalogExtRepository repository;

    public CatalogExtServiceImpl(CatalogExtRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public AttributeResponse createAttribute(AttributeRequest request) {
        return repository.createAttribute(request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttributeResponse> listAttributes() {
        return repository.listAttributes();
    }

    @Override
    @Transactional(readOnly = true)
    public AttributeResponse getAttribute(UUID id) {
        return repository.getAttribute(id);
    }

    @Override
    @Transactional
    public void setProductAttributeValues(UUID productId, Map<String, Object> values) {
        repository.setProductAttributeValues(productId, values);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getProductAttributeValues(UUID productId) {
        return repository.getProductAttributeValues(productId);
    }

    @Override
    @Transactional
    public VariantResponse createVariant(UUID productId, VariantRequest request) {
        return repository.createVariant(productId, request);
    }

    @Override
    @Transactional
    public VariantResponse updateVariant(UUID variantId, VariantRequest request) {
        return repository.updateVariant(variantId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VariantResponse> listVariants(UUID productId) {
        return repository.listVariants(productId);
    }

    @Override
    @Transactional(readOnly = true)
    public VariantResponse getVariant(UUID variantId) {
        return repository.getVariant(variantId);
    }

    @Override
    @Transactional
    public ProductMediaResponse addMedia(UUID productId, ProductMediaRequest request) {
        return repository.addMedia(productId, request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductMediaResponse> listMedia(UUID productId) {
        return repository.listMedia(productId);
    }

    @Override
    @Transactional
    public ProductMediaResponse setPrimaryMedia(UUID productId, UUID mediaId) {
        return repository.setPrimaryMedia(productId, mediaId);
    }

    @Override
    @Transactional
    public void deleteMedia(UUID productId, UUID mediaId) {
        repository.deleteMedia(productId, mediaId);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductMediaResponse getMedia(UUID mediaId) {
        return repository.getMedia(mediaId);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SearchProductResponse> search(SearchRequest request) {
        return repository.search(request);
    }

    @Override
    @Transactional
    public RecommendationRuleResponse createRule(RecommendationRuleRequest request) {
        return repository.createRule(request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecommendationRuleResponse> listRules() {
        return repository.listRules();
    }

    @Override
    @Transactional
    public RecommendationRuleResponse setRuleActive(UUID id, boolean active) {
        return repository.setRuleActive(id, active);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SearchProductResponse> homepageRecommendations(int limit) {
        return repository.homepageRecommendations(limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SearchProductResponse> productRecommendations(UUID productId, int limit) {
        return repository.productRecommendations(productId, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SearchProductResponse> cartRecommendations(List<UUID> productIds, int limit) {
        return repository.cartRecommendations(productIds, limit);
    }
}
