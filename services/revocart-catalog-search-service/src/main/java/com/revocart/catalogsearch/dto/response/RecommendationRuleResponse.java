package com.revocart.catalogsearch.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RecommendationRuleResponse(UUID id, String name, String ruleType, int priority, boolean active,
                                         Map<String, Object> parameters, Instant createdAt, Instant updatedAt) {
}
