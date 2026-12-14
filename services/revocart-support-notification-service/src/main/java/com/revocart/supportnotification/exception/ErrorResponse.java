package com.revocart.supportnotification.exception;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        String correlationId,
        List<FieldErrorDetail> fieldErrors
) {
    public record FieldErrorDetail(String field, String code, String message) {
    }
}
