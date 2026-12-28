package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "One page of results.")
public record PageResponse<T>(
        @Schema(description = "Items on this page.")
        List<T> content,
        @Schema(description = "Zero-based page index.")
        int page,
        @Schema(description = "Page size.")
        int size,
        @Schema(description = "Total number of items.")
        long totalElements,
        @Schema(description = "Total number of pages.")
        int totalPages,
        @Schema(description = "True on the first page.")
        boolean first,
        @Schema(description = "True on the last page.")
        boolean last) {
}
