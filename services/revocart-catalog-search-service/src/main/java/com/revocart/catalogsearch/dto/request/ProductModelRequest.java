
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ProductModelRequest(

        @NotNull(message = "Brand ID is required")
        UUID brandId,

        @NotNull(message = "Category ID is required")
        UUID categoryId,

        @NotBlank(message = "Model name is required")
        @Size(min = 2, max = 200,
                message = "Model name must contain between 2 and 200 characters")
        String name,

        @NotBlank(message = "Model number is required")
        @Size(min = 2, max = 100,
                message = "Model number must contain between 2 and 100 characters")
        String modelNumber,

        @Size(max = 1000,
                message = "Description must not exceed 1000 characters")
        String description

) {
}
