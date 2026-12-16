
package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.Size;

public record ProductModerationRequest(

        @Size(
                max = 1000,
                message = "Moderation comment must not exceed 1000 characters"
        )
        String comment,

        @Size(
                max = 1000,
                message = "Rejection reason must not exceed 1000 characters"
        )
        String rejectionReason

) {
}
