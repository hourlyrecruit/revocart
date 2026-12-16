
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProductRequest(

        @NotBlank(message = "Product title is required")
        @Size(min = 2, max = 255,
                message = "Product title must contain between 2 and 255 characters")
        String title,

        @Size(max = 2000,
                message = "Description must not exceed 2000 characters")
        String description,

        @Size(max = 32,
                message = "Refurbishment grade must not exceed 32 characters")
        String refurbishmentGrade

) {
}
