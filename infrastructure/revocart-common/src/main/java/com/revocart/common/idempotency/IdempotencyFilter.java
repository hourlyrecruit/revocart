package com.revocart.common.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    private static final int MAX_KEY_LENGTH = 120;
    private static final String MUTATING_METHODS = "POST,PUT,PATCH,DELETE";

    private final IdempotencyStore store;

    public IdempotencyFilter(IdempotencyStore store) {
        this.store = store;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String method = request.getMethod();
        if (!isMutating(method)) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (key == null || key.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        key = key.trim();
        if (key.length() > MAX_KEY_LENGTH) {
            response.setStatus(400);
            response.setContentType("application/json");
            response.getWriter().write("{\"code\":\"IDEMPOTENCY_KEY_TOO_LONG\",\"message\":\"Idempotency-Key exceeds max length.\"}");
            return;
        }

        String scope = request.getRequestURI() + "::" + request.getRemoteUser();
        var existing = store.find(key, scope);
        if (existing.isPresent()) {
            var record = existing.get();
            response.setStatus(record.status());
            response.setContentType("application/json");
            response.getWriter().write(record.responseBody());
            return;
        }

        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        filterChain.doFilter(request, wrappedResponse);

        int status = wrappedResponse.getStatus();
        String body = new String(wrappedResponse.getContentAsByteArray(), StandardCharsets.UTF_8);
        store.save(new IdempotencyStore.IdempotencyRecord(key, scope, status, body, System.currentTimeMillis()));

        wrappedResponse.copyBodyToResponse();
    }

    private boolean isMutating(String method) {
        return MUTATING_METHODS.contains(method.toUpperCase());
    }
}