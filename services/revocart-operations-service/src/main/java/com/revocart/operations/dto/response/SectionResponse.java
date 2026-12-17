package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.SectionItemResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SectionResponse(UUID id, String sectionKey, String title, String sectionType, int displayOrder,
                                  Instant startsAt, Instant endsAt, boolean active, UUID createdBy,
                                  Instant createdAt, Instant updatedAt, List<SectionItemResponse> items) {
    }
