package com.revocart.catalogsearch.service;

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

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CatalogExtService {
    AttributeResponse createAttribute(AttributeRequest request);

    List<AttributeResponse> listAttributes();

    AttributeResponse getAttribute(UUID id);

    void setProductAttributeValues(UUID productId, Map<String, Object> values);

    Map<String, Object> getProductAttributeValues(UUID productId);

    VariantResponse createVariant(UUID productId, VariantRequest request);

    VariantResponse updateVariant(UUID variantId, VariantRequest request);

    List<VariantResponse> listVariants(UUID productId);

    VariantResponse getVariant(UUID variantId);

    ProductMediaResponse addMedia(UUID productId, ProductMediaRequest request);

    List<ProductMediaResponse> listMedia(UUID productId);

    ProductMediaResponse setPrimaryMedia(UUID productId, UUID mediaId);

    void deleteMedia(UUID productId, UUID mediaId);

    ProductMediaResponse getMedia(UUID mediaId);

    PageResponse<SearchProductResponse> search(SearchRequest request);

    RecommendationRuleResponse createRule(RecommendationRuleRequest request);

    List<RecommendationRuleResponse> listRules();

    RecommendationRuleResponse setRuleActive(UUID id, boolean active);

    List<SearchProductResponse> homepageRecommendations(int limit);

    List<SearchProductResponse> productRecommendations(UUID productId, int limit);

    List<SearchProductResponse> cartRecommendations(List<UUID> productIds, int limit);
}
