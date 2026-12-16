package com.revocart.catalogsearch.dto.request;

import java.util.Map;
import java.util.UUID;

public record RecommendationRuleRequest(String name, String ruleType, Integer priority,
                                        Map<String, Object> parameters) {
}
