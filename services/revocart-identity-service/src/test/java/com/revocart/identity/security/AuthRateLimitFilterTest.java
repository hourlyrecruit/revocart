package com.revocart.identity.security;

import com.revocart.identity.config.IdentityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRateLimitFilterTest {

    private IdentityProperties properties;
    private AuthRateLimitFilter filter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        properties = new IdentityProperties();
        properties.getRateLimit().setMaxRequests(1);
        properties.getRateLimit().setWindow(Duration.ofMinutes(1));

        ObjectProvider<StringRedisTemplate> provider = Mockito.mock(ObjectProvider.class);
        filter = new AuthRateLimitFilter(
                new AuthRateLimiter(properties, provider),
                properties,
                new ObjectMapper());
    }

    @Test
    void secondLoginAttemptFromSameClientReturns429() throws Exception {
        MockHttpServletRequest first = loginRequest("203.0.113.10");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(first, firstResponse, new MockFilterChain());
        assertThat(firstResponse.getStatus()).isEqualTo(HttpStatus.OK.value());

        MockHttpServletRequest second = loginRequest("203.0.113.10");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(second, secondResponse, new MockFilterChain());

        assertThat(secondResponse.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(secondResponse.getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(secondResponse.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
        assertThat(secondResponse.getContentAsString()).contains("/api/v1/auth/login");
    }

    @Test
    void passwordResetEndpointsAreLimited() throws Exception {
        for (String path : new String[]{
                "/api/v1/auth/password-reset/request",
                "/api/v1/auth/password-reset/confirm"}) {
            MockHttpServletRequest first = new MockHttpServletRequest("POST", path);
            first.setRemoteAddr("203.0.113.20");
            MockHttpServletResponse firstResponse = new MockHttpServletResponse();
            filter.doFilter(first, firstResponse, new MockFilterChain());
            assertThat(firstResponse.getStatus()).isEqualTo(HttpStatus.OK.value());

            MockHttpServletRequest second = new MockHttpServletRequest("POST", path);
            second.setRemoteAddr("203.0.113.20");
            MockHttpServletResponse secondResponse = new MockHttpServletResponse();
            filter.doFilter(second, secondResponse, new MockFilterChain());
            assertThat(secondResponse.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }
    }

    @Test
    void otherPathsAreNotLimited() throws Exception {
        properties.getRateLimit().setMaxRequests(0);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Test
    void limitCanBeDisabledByConfiguration() throws Exception {
        properties.getRateLimit().setEnabled(false);
        properties.getRateLimit().setMaxRequests(0);

        filter.doFilter(loginRequest("203.0.113.10"), new MockHttpServletResponse(), new MockFilterChain());
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(loginRequest("203.0.113.10"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    private MockHttpServletRequest loginRequest(String clientIp) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr(clientIp);
        return request;
    }
}
