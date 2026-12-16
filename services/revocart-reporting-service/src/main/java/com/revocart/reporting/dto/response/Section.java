package com.revocart.reporting.dto.response;

import java.util.Map;

public record Section(String service, String section, boolean available,
                      Map<String, Object> data, Integer httpStatus, String error) {
}
