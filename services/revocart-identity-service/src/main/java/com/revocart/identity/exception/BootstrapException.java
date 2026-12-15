package com.revocart.identity.exception;

/**
 * Raised when the one-time administrator bootstrap cannot proceed.
 * Messages must stay safe to log and must never contain credentials.
 */
public class BootstrapException extends RuntimeException {

    public BootstrapException(String message) {
        super(message);
    }
}
