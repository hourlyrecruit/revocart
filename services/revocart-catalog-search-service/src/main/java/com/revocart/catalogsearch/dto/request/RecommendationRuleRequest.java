package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Request to create or update a recommendation rule.")
public record RecommendationRuleRequest(
        @Schema(description = "Rule name.") String name,
        @Schema(description = "Rule type key.") String ruleType,
        @Schema(description = "Optional priority value.") Integer priority,
        @Schema(description = "Optional rule parameters.") Map<String, Object> parameters) {
}
