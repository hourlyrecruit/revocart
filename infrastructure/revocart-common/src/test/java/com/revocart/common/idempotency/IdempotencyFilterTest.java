package com.revocart.common.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyFilterTest {

    private static final String PATH = "/api/v1/payments";
    private static final String KEY = "pay-key-1";
    private static final String USER = "buyer-1";

    private final InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
    private final IdempotencyFilter filter = new IdempotencyFilter(store);

    private MockHttpServletRequest request() {
        return request(KEY);
    }

    private MockHttpServletRequest request(String idempotencyKey) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", PATH);
        request.addHeader("Idempotency-Key", idempotencyKey);
        request.setRemoteUser(USER);
        return request;
    }

    private FilterChain chain(AtomicInteger calls, int status, String body) {
        return (servletRequest, servletResponse) -> {
            calls.incrementAndGet();
            HttpServletResponse response = (HttpServletResponse) servletResponse;
            response.setStatus(status);
            response.setContentType("application/json");
            response.getWriter().write(body);
        };
    }

    @Test
    void serverErrorIsNotCachedAndRetryReachesHandler() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(request(), firstResponse,
                chain(calls, 502, "{\"code\":\"ORDER_CONFIRMATION_FAILED\"}"));

        MockHttpServletResponse retryResponse = new MockHttpServletResponse();
        filter.doFilter(request(), retryResponse,
                chain(calls, 201, "{\"status\":\"PENDING_COD\"}"));

        assertThat(calls).hasValue(2);
        assertThat(firstResponse.getStatus()).isEqualTo(502);
        assertThat(firstResponse.getContentAsString()).contains("ORDER_CONFIRMATION_FAILED");
        assertThat(retryResponse.getStatus()).isEqualTo(201);
        assertThat(retryResponse.getContentAsString()).contains("PENDING_COD");
        assertThat(store.find(KEY, PATH + "::" + USER))
                .get()
                .extracting(IdempotencyStore.IdempotencyRecord::status)
                .isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 404, 409, 422})
    void clientErrorIsStillCachedAsBefore(int status) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String body = "{\"code\":\"CLIENT_ERROR_" + status + "\"}";
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(request(), firstResponse, chain(calls, status, body));

        MockHttpServletResponse replayResponse = new MockHttpServletResponse();
        filter.doFilter(request(), replayResponse, chain(calls, 201, "{\"status\":\"SHOULD_NOT_RUN\"}"));

        assertThat(calls).hasValue(1);
        assertThat(firstResponse.getStatus()).isEqualTo(status);
        assertThat(replayResponse.getStatus()).isEqualTo(status);
        assertThat(replayResponse.getContentAsString()).isEqualTo(body);
        assertThat(store.find(KEY, PATH + "::" + USER))
                .get()
                .extracting(IdempotencyStore.IdempotencyRecord::status)
                .isEqualTo(status);
    }

    @Test
    void oversizedIdempotencyKeyIsRejectedWithoutCallingHandler() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String longKey = "k".repeat(121);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request(longKey), response, chain(calls, 201, "{\"status\":\"SHOULD_NOT_RUN\"}"));

        assertThat(calls).hasValue(0);
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .isEqualTo("{\"code\":\"IDEMPOTENCY_KEY_TOO_LONG\",\"message\":\"Idempotency-Key exceeds max length.\"}");
        assertThat(store.find(longKey, PATH + "::" + USER)).isEmpty();
    }

    @Test
    void keyAtMaxLengthIsAccepted() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String maxKey = "k".repeat(120);
        String body = "{\"status\":\"PENDING_COD\"}";
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request(maxKey), response, chain(calls, 201, body));

        assertThat(calls).hasValue(1);
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getContentAsString()).isEqualTo(body);
        assertThat(store.find(maxKey, PATH + "::" + USER)).isPresent();
    }

    @Test
    void successfulResponseIsStillReplayedWithoutCallingHandler() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String body = "{\"status\":\"PENDING_COD\"}";
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(request(), firstResponse, chain(calls, 201, body));

        MockHttpServletResponse replayResponse = new MockHttpServletResponse();
        filter.doFilter(request(), replayResponse, chain(calls, 500, "{\"code\":\"SHOULD_NOT_RUN\"}"));

        assertThat(calls).hasValue(1);
        assertThat(firstResponse.getStatus()).isEqualTo(201);
        assertThat(firstResponse.getContentAsString()).isEqualTo(body);
        assertThat(replayResponse.getStatus()).isEqualTo(201);
        assertThat(replayResponse.getContentAsString()).isEqualTo(body);
    }
}
