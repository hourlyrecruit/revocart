
package com.revocart.catalogsearch.dto.response;

import com.revocart.catalogsearch.entity.PublicationStatus;

import java.time.Instant;
import java.util.UUID;

public record ProductModerationResponse(

        UUID id,

        UUID productId,

        UUID moderatorId,

        PublicationStatus decision,

        String moderationComment,

        String rejectionReason,

        Instant moderatedAt,

        Instant createdAt

) {
}
