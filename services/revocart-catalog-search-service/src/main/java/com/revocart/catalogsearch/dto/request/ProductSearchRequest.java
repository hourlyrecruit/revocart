
package com.revocart.catalogsearch.dto.request;

import com.revocart.catalogsearch.entity.ProductType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ProductSearchRequest(

        @Size(
                max = 200,
                message = "Search query must not exceed 200 characters"
        )
        String query,

        UUID categoryId,

        UUID brandId,

        ProductType productType,

        @Min(
                value = 0,
                message = "Page number cannot be negative"
        )
        Integer page,

        @Min(
                value = 1,
                message = "Page size must be at least 1"
        )
        @Max(
                value = 100,
                message = "Page size cannot exceed 100"
        )
        Integer size,

        @Pattern(
                regexp = "^(relevance|title|createdAt|updatedAt|publishedAt)$",
                message = "Invalid sort field"
        )
        String sortBy,

        @Pattern(
                regexp = "(?i)^(ASC|DESC)$",
                message = "Sort direction must be ASC or DESC"
        )
        String sortDirection

) {
}
