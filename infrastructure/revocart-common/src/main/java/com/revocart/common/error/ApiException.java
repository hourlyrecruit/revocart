package com.revocart.common.error;

import org.springframework.http.HttpStatus;

/**
 * Base exception carrying an HTTP status and a machine-readable code (OD-13).
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
