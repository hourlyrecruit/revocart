package com.revocart.reporting.exception;

import org.springframework.http.HttpStatus;

/** Business error carrying the HTTP status and the machine-readable code for ErrorResponse. */
public class ReportingException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ReportingException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static ReportingException badRequest(String code, String message) {
        return new ReportingException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static ReportingException notFound(String code, String message) {
        return new ReportingException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ReportingException forbidden(String code, String message) {
        return new ReportingException(HttpStatus.FORBIDDEN, code, message);
    }
}
