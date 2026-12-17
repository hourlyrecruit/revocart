package com.revocart.reporting.event;

/** Poison message: retrying cannot help, so the error handler routes it straight to the DLQ. */
public class MalformedEventException extends RuntimeException {
    public MalformedEventException(String message) {
        super(message);
    }

    public MalformedEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
