package com.revocart.supportnotification.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends com.revocart.common.error.ApiException {

    public ApiException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }

    public HttpStatus getStatus() {
        return status();
    }

    public String getCode() {
        return code();
    }
}
