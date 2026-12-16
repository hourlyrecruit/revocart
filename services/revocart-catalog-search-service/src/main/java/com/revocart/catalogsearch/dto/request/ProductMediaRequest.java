
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProductMediaRequest(

        @NotBlank(message = "Media URL or storage key is required")
        @Size(max = 1000,
                message = "Media URL or storage key must not exceed 1000 characters")
        String storageKey,

        @NotBlank(message = "Media type is required")
        @Size(max = 50,
                message = "Media type must not exceed 50 characters")
        String mediaType,

        @Size(max = 255,
                message = "File name must not exceed 255 characters")
        String fileName,

        @Size(max = 500,
                message = "Alt text must not exceed 500 characters")
        String altText,

        @NotNull(message = "Display order is required")
        @Min(value = 0, message = "Display order cannot be negative")
        Integer displayOrder,

        boolean primary

) {
}
