package com.revocart.operations.dto.response;

import java.time.Instant;

public record CustomerTimelineEntry(String fromStatus, String toStatus, String description,
                                        Instant occurredAt) {
    }
