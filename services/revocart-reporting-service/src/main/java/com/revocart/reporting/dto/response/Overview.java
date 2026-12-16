package com.revocart.reporting.dto.response;

import java.time.Instant;
import java.util.Map;

public record Overview(Instant generatedAt, boolean degraded, Map<String, Section> sections) {
}
