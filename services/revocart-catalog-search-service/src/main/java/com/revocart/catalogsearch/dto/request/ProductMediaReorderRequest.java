
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ProductMediaReorderRequest(

        @NotEmpty(message = "Media ID list cannot be empty")
        List<@NotNull UUID> mediaIds

) {
}
