package com.revocart.common.error;

import java.time.Instant;

/**
 * Uniform error envelope for all RevoCart services (OD-13).
 *
 * <p>Every error response uses this shape so clients can parse failures consistently.</p>
 */
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        String traceId) {
}
