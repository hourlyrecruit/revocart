
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BrandRequest(

        @NotBlank(message = "Brand name is required")
        @Size(min = 2, max = 150,
                message = "Brand name must contain between 2 and 150 characters")
        String name,

        @NotBlank(message = "Brand slug is required")
        @Size(max = 180,
                message = "Brand slug must not exceed 180 characters")
        @Pattern(
                regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
                message = "Brand slug must contain lowercase letters, numbers and hyphens"
        )
        String slug,

        @Size(max = 1000,
                message = "Brand description must not exceed 1000 characters")
        String description,

        @Size(max = 500,
                message = "Brand logo URL must not exceed 500 characters")
        String logoUrl

) {
}
