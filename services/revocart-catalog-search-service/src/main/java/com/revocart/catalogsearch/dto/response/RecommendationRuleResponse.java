package com.revocart.catalogsearch.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Recommendation rule details.")
public record RecommendationRuleResponse(
        @Schema(description = "Rule ID.") UUID id,
        @Schema(description = "Rule name.") String name,
        @Schema(description = "Rule type key.") String ruleType,
        @Schema(description = "Priority value.") int priority,
        @Schema(description = "True when the rule is active.") boolean active,
        @Schema(description = "Rule parameters.") Map<String, Object> parameters,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
