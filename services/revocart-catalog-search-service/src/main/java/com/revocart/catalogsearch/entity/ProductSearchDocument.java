
package com.revocart.catalogsearch.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Document(indexName = "revocart_products")
public class ProductSearchDocument {

    @Id
    private UUID id;

    @MultiField(
            mainField = @Field(type = FieldType.Text),
            otherFields = {
                    @InnerField(
                            suffix = "keyword",
                            type = FieldType.Keyword
                    )
            }
    )
    private String title;

    @Field(type = FieldType.Text)
    private String description;

    @Field(type = FieldType.Keyword)
    private String sku;

    @Field(type = FieldType.Keyword)
    private UUID modelId;

    @Field(type = FieldType.Keyword)
    private UUID brandId;

    @Field(type = FieldType.Text)
    private String brandName;

    @Field(type = FieldType.Keyword)
    private UUID categoryId;

    @Field(type = FieldType.Text)
    private String categoryName;

    @Field(type = FieldType.Keyword)
    private String productType;

    @Field(type = FieldType.Keyword)
    private String refurbishmentGrade;

    @Field(type = FieldType.Text)
    private List<String> attributes;

    @Field(type = FieldType.Keyword)
    private List<String> mediaUrls;

    @Field(type = FieldType.Date)
    private Instant publishedAt;

    @Field(type = FieldType.Date)
    private Instant createdAt;

    @Field(type = FieldType.Date)
    private Instant updatedAt;

    protected ProductSearchDocument() {
    }

    public ProductSearchDocument(
            UUID id,
            String title,
            String description,
            String sku,
            UUID modelId,
            UUID brandId,
            String brandName,
            UUID categoryId,
            String categoryName,
            String productType,
            String refurbishmentGrade,
            List<String> attributes,
            List<String> mediaUrls,
            Instant publishedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.sku = sku;
        this.modelId = modelId;
        this.brandId = brandId;
        this.brandName = brandName;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.productType = productType;
        this.refurbishmentGrade = refurbishmentGrade;
        this.attributes = attributes;
        this.mediaUrls = mediaUrls;
        this.publishedAt = publishedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getSku() {
        return sku;
    }

    public UUID getModelId() {
        return modelId;
    }

    public UUID getBrandId() {
        return brandId;
    }

    public String getBrandName() {
        return brandName;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public String getProductType() {
        return productType;
    }

    public String getRefurbishmentGrade() {
        return refurbishmentGrade;
    }

    public List<String> getAttributes() {
        return attributes;
    }

    public List<String> getMediaUrls() {
        return mediaUrls;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
