
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CategoryRequest(

        @NotBlank(message = "Category name is required")
        @Size(min = 2, max = 150,
                message = "Category name must contain between 2 and 150 characters")
        String name,

        @NotBlank(message = "Category slug is required")
        @Size(max = 180,
                message = "Category slug must not exceed 180 characters")
        @Pattern(
                regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
                message = "Category slug must contain lowercase letters, numbers and hyphens"
        )
        String slug,

        @Size(max = 1000,
                message = "Description must not exceed 1000 characters")
        String description,

        UUID parentCategoryId

) {
}
