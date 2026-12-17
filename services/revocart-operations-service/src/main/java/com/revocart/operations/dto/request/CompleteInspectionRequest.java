package com.revocart.operations.dto.request;

import java.util.List;
import java.util.Map;

public record CompleteInspectionRequest(String result, String findings,
                                            Map<String, Object> tests, List<String> photos,
                                            String customerVisibleMessage, String internalNotes) {
    }
