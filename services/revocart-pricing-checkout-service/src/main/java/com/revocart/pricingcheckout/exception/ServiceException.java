package com.revocart.pricingcheckout.exception;

import org.springframework.http.HttpStatus;

public class ServiceException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    public ServiceException(HttpStatus status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
    public static ServiceException notFound(String message) { return new ServiceException(HttpStatus.NOT_FOUND, "NOT_FOUND", message); }
    public static ServiceException conflict(String message) { return new ServiceException(HttpStatus.CONFLICT, "CONFLICT", message); }
    public static ServiceException unavailable(String message) { return new ServiceException(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", message); }
    public static ServiceException invalid(String message) { return new ServiceException(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE_VIOLATION", message); }
}
