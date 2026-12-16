
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ProductAttributeRequest(

        @NotNull(message = "Model ID is required")
        UUID modelId,

        @NotBlank(message = "Attribute name is required")
        @Size(min = 2, max = 150,
                message = "Attribute name must contain between 2 and 150 characters")
        String name,

        @NotBlank(message = "Attribute value is required")
        @Size(max = 500,
                message = "Attribute value must not exceed 500 characters")
        String value,

        @Size(max = 50,
                message = "Attribute unit must not exceed 50 characters")
        String unit,

        @Size(max = 100,
                message = "Attribute group must not exceed 100 characters")
        String attributeGroup

) {
}
