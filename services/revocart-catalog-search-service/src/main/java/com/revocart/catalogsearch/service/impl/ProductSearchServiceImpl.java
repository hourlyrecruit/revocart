
package com.revocart.catalogsearch.service.impl;

import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchAggregation;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchAggregations;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.revocart.catalogsearch.dto.request.ProductSearchRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.dto.response.ProductFacetResponse;
import com.revocart.catalogsearch.dto.response.ProductSearchResponse;

import com.revocart.catalogsearch.entity.ProductSearchDocument;
import com.revocart.catalogsearch.entity.ProductType;
import com.revocart.catalogsearch.entity.PublicationStatus;

import com.revocart.catalogsearch.repository.BrandRepository;
import com.revocart.catalogsearch.repository.CategoryRepository;

import com.revocart.catalogsearch.service.ProductSearchService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProductSearchServiceImpl implements ProductSearchService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_AUTOCOMPLETE_RESULTS = 10;
    private static final int MAX_FACET_BUCKETS = 100;

    private static final String INDEX_NAME = "revocart_products";

    private final ElasticsearchOperations elasticsearchOperations;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    public ProductSearchServiceImpl(
            ElasticsearchOperations elasticsearchOperations,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository
    ) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
    }

    // ---------------------------------------------------------
    // PRODUCT SEARCH
    // ---------------------------------------------------------

    @Override
    public ProductSearchResponse searchProducts(
            ProductSearchRequest request
    ) {

        int pageNumber = request.page() == null
                ? 0
                : Math.max(request.page(), 0);

        int requestedSize = request.size() == null || request.size() <= 0
                ? DEFAULT_PAGE_SIZE
                : request.size();

        int pageSize = Math.min(requestedSize, MAX_PAGE_SIZE);

        NativeQuery query = NativeQuery.builder()
                .withQuery(buildSearchQuery(request))
                .withPageable(PageRequest.of(pageNumber, pageSize))
                .build();

        String sortField = validateSortField(request.sortBy());

        if (!"relevance".equals(sortField)) {

            query = NativeQuery.builder()
                    .withQuery(buildSearchQuery(request))
                    .withPageable(PageRequest.of(pageNumber, pageSize))
                    .withSort(buildSort(sortField, request.sortDirection()))
                    .build();
        }

        SearchHits<ProductSearchDocument> searchHits =
                elasticsearchOperations.search(
                        query,
                        ProductSearchDocument.class
                );

        List<ProductDetailResponse> products =
                searchHits.getSearchHits()
                        .stream()
                        .map(hit -> toProductResponse(hit.getContent()))
                        .toList();

        long totalElements = searchHits.getTotalHits();

        int totalPages = (int) Math.ceil(
                (double) totalElements / pageSize
        );

        boolean hasNext = pageNumber + 1 < totalPages;

        boolean hasPrevious = pageNumber > 0;

        return new ProductSearchResponse(
                products,
                totalElements,
                totalPages,
                pageNumber,
                pageSize,
                hasNext,
                hasPrevious
        );
    }

    // ---------------------------------------------------------
    // BUILD SEARCH QUERY
    // ---------------------------------------------------------

    private Query buildSearchQuery(ProductSearchRequest request) {

        BoolQuery.Builder boolQuery = new BoolQuery.Builder();

        // Only published products are searchable.

        boolQuery.filter(
                Query.of(q -> q.exists(
                        e -> e.field("publishedAt")
                ))
        );

        // Full-text search.

        if (request.query() != null && !request.query().isBlank()) {

            String searchTerm = request.query().trim();

            boolQuery.must(
                    Query.of(q -> q.multiMatch(m -> m
                            .query(searchTerm)
                            .fields(
                                    "title^3",
                                    "description",
                                    "sku^3",
                                    "brandName^2",
                                    "categoryName"
                            )
                    ))
            );
        }

        // Category filter.

        if (request.categoryId() != null) {

            boolQuery.filter(
                    Query.of(q -> q.term(t -> t
                            .field("categoryId")
                            .value(request.categoryId().toString())
                    ))
            );
        }

        // Brand filter.

        if (request.brandId() != null) {

            boolQuery.filter(
                    Query.of(q -> q.term(t -> t
                            .field("brandId")
                            .value(request.brandId().toString())
                    ))
            );
        }

        // Product type filter.

        if (request.productType() != null) {

            boolQuery.filter(
                    Query.of(q -> q.term(t -> t
                            .field("productType")
                            .value(request.productType().name())
                    ))
            );
        }

        return Query.of(q -> q.bool(boolQuery.build()));
    }

    // ---------------------------------------------------------
    // SORTING
    // ---------------------------------------------------------

    private String validateSortField(String sortBy) {

        if (sortBy == null || sortBy.isBlank()) {
            return "relevance";
        }

        return switch (sortBy) {
            case "relevance",
                 "title",
                 "createdAt",
                 "updatedAt",
                 "publishedAt" -> sortBy;

            default -> "relevance";
        };
    }

    private SortOptions buildSort(
            String sortField,
            String sortDirection
    ) {

        SortOrder order = "DESC".equalsIgnoreCase(sortDirection)
                ? SortOrder.Desc
                : SortOrder.Asc;

        String elasticsearchField = "title".equals(sortField)
                ? "title.keyword"
                : sortField;

        return SortOptions.of(sort -> sort.field(
                field -> field
                        .field(elasticsearchField)
                        .order(order)
        ));
    }

    // ---------------------------------------------------------
    // AUTOCOMPLETE SUGGESTIONS
    // ---------------------------------------------------------

    @Override
    public List<String> getAutocompleteSuggestions(String query) {

        if (query == null || query.isBlank()) {
            return List.of();
        }

        String searchTerm = query.trim();

        BoolQuery.Builder boolQuery = new BoolQuery.Builder();

        boolQuery.filter(
                Query.of(q -> q.exists(
                        e -> e.field("publishedAt")
                ))
        );

        boolQuery.should(
                Query.of(q -> q.multiMatch(m -> m
                        .query(searchTerm)
                        .type(co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType.BoolPrefix)
                        .fields(
                                "title",
                                "brandName",
                                "categoryName"
                        )
                ))
        );

        boolQuery.should(
                Query.of(q -> q.prefix(p -> p
                        .field("sku")
                        .value(searchTerm.toLowerCase(Locale.ROOT))
                ))
        );

        boolQuery.minimumShouldMatch("1");

        NativeQuery autocompleteQuery = NativeQuery.builder()
                .withQuery(Query.of(q -> q.bool(boolQuery.build())))
                .withPageable(
                        PageRequest.of(0, MAX_AUTOCOMPLETE_RESULTS)
                )
                .build();

        SearchHits<ProductSearchDocument> searchHits =
                elasticsearchOperations.search(
                        autocompleteQuery,
                        ProductSearchDocument.class
                );

        return searchHits.getSearchHits()
                .stream()
                .map(hit -> hit.getContent().getTitle())
                .filter(title -> title != null && !title.isBlank())
                .distinct()
                .toList();
    }

    // ---------------------------------------------------------
    // PRODUCT FACETS
    // ---------------------------------------------------------

    @Override
    public ProductFacetResponse getProductFacets(
            ProductSearchRequest request
    ) {

        NativeQuery facetQuery = NativeQuery.builder()
                .withQuery(buildSearchQuery(request))
                .withPageable(PageRequest.of(0, 1))

                .withAggregation(
                        "categories",
                        co.elastic.clients.elasticsearch._types.aggregations.Aggregation.of(
                                aggregation -> aggregation.terms(
                                        terms -> terms
                                                .field("categoryId")
                                                .size(MAX_FACET_BUCKETS)
                                )
                        )
                )

                .withAggregation(
                        "brands",
                        co.elastic.clients.elasticsearch._types.aggregations.Aggregation.of(
                                aggregation -> aggregation.terms(
                                        terms -> terms
                                                .field("brandId")
                                                .size(MAX_FACET_BUCKETS)
                                )
                        )
                )

                .withAggregation(
                        "productTypes",
                        co.elastic.clients.elasticsearch._types.aggregations.Aggregation.of(
                                aggregation -> aggregation.terms(
                                        terms -> terms
                                                .field("productType")
                                                .size(MAX_FACET_BUCKETS)
                                )
                        )
                )

                .build();

        SearchHits<ProductSearchDocument> searchHits =
                elasticsearchOperations.search(
                        facetQuery,
                        ProductSearchDocument.class
                );

        if (!(searchHits.getAggregations()
                instanceof ElasticsearchAggregations aggregations)) {

            return new ProductFacetResponse(
                    List.of(),
                    List.of(),
                    List.of()
            );
        }

        List<ProductFacetResponse.CategoryFacet> categories =
                extractCategoryFacets(aggregations);

        List<ProductFacetResponse.BrandFacet> brands =
                extractBrandFacets(aggregations);

        List<ProductFacetResponse.ProductTypeFacet> productTypes =
                extractProductTypeFacets(aggregations);

        return new ProductFacetResponse(
                categories,
                brands,
                productTypes
        );
    }

    // ---------------------------------------------------------
    // CATEGORY FACETS
    // ---------------------------------------------------------

    private List<ProductFacetResponse.CategoryFacet> extractCategoryFacets(
            ElasticsearchAggregations aggregations
    ) {

        ElasticsearchAggregation aggregation =
                aggregations.get("categories");

        if (aggregation == null
                || !aggregation.aggregation().getAggregate().isSterms()) {

            return List.of();
        }

        List<StringTermsBucket> buckets =
                aggregation.aggregation()
                        .getAggregate()
                        .sterms()
                        .buckets()
                        .array();

        List<UUID> categoryIds = buckets.stream()
                .map(bucket -> UUID.fromString(
                        bucket.key().stringValue()
                ))
                .toList();

        Map<UUID, String> categoryNames = new HashMap<>();

        categoryRepository.findAllById(categoryIds)
                .forEach(category ->
                        categoryNames.put(
                                category.getId(),
                                category.getName()
                        )
                );

        List<ProductFacetResponse.CategoryFacet> result =
                new ArrayList<>();

        for (StringTermsBucket bucket : buckets) {

            UUID categoryId = UUID.fromString(
                    bucket.key().stringValue()
            );

            result.add(
                    new ProductFacetResponse.CategoryFacet(
                            categoryId,
                            categoryNames.getOrDefault(
                                    categoryId,
                                    "Unknown"
                            ),
                            bucket.docCount()
                    )
            );
        }

        return result;
    }

    // ---------------------------------------------------------
    // BRAND FACETS
    // ---------------------------------------------------------

    private List<ProductFacetResponse.BrandFacet> extractBrandFacets(
            ElasticsearchAggregations aggregations
    ) {

        ElasticsearchAggregation aggregation =
                aggregations.get("brands");

        if (aggregation == null
                || !aggregation.aggregation().getAggregate().isSterms()) {

            return List.of();
        }

        List<StringTermsBucket> buckets =
                aggregation.aggregation()
                        .getAggregate()
                        .sterms()
                        .buckets()
                        .array();

        List<UUID> brandIds = buckets.stream()
                .map(bucket -> UUID.fromString(
                        bucket.key().stringValue()
                ))
                .toList();

        Map<UUID, String> brandNames = new HashMap<>();

        brandRepository.findAllById(brandIds)
                .forEach(brand ->
                        brandNames.put(
                                brand.getId(),
                                brand.getName()
                        )
                );

        List<ProductFacetResponse.BrandFacet> result =
                new ArrayList<>();

        for (StringTermsBucket bucket : buckets) {

            UUID brandId = UUID.fromString(
                    bucket.key().stringValue()
            );

            result.add(
                    new ProductFacetResponse.BrandFacet(
                            brandId,
                            brandNames.getOrDefault(
                                    brandId,
                                    "Unknown"
                            ),
                            bucket.docCount()
                    )
            );
        }

        return result;
    }

    // ---------------------------------------------------------
    // PRODUCT TYPE FACETS
    // ---------------------------------------------------------

    private List<ProductFacetResponse.ProductTypeFacet>
    extractProductTypeFacets(
            ElasticsearchAggregations aggregations
    ) {

        ElasticsearchAggregation aggregation =
                aggregations.get("productTypes");

        if (aggregation == null
                || !aggregation.aggregation().getAggregate().isSterms()) {

            return List.of();
        }

        return aggregation.aggregation()
                .getAggregate()
                .sterms()
                .buckets()
                .array()
                .stream()
                .map(bucket ->
                        new ProductFacetResponse.ProductTypeFacet(
                                bucket.key().stringValue(),
                                bucket.docCount()
                        )
                )
                .toList();
    }

    // ---------------------------------------------------------
    // POPULAR SEARCH SUGGESTIONS
    // ---------------------------------------------------------

    @Override
    public List<String> getPopularSearchSuggestions(String query) {

        /*
         * This is currently an autocomplete fallback.
         *
         * Actual popularity ranking requires a search-history
         * index or analytics data containing search frequencies.
         */

        return getAutocompleteSuggestions(query);
    }

    // ---------------------------------------------------------
    // MAP SEARCH DOCUMENT TO PRODUCT RESPONSE
    // ---------------------------------------------------------

    private ProductDetailResponse toProductResponse(
            ProductSearchDocument document
    ) {

        return new ProductDetailResponse(
                document.getId(),
                document.getModelId(),
                document.getSku(),
                document.getTitle(),
                ProductType.valueOf(
                        document.getProductType().toUpperCase(Locale.ROOT)
                ),
                document.getRefurbishmentGrade(),
                PublicationStatus.PUBLISHED,
                document.getDescription(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );
    }
}
