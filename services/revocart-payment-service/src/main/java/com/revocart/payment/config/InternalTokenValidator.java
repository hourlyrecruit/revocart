package com.revocart.payment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class InternalTokenValidator {

    private static final String WEAK_DEFAULT = "revocart-local-internal-token";
    private static final int MIN_LENGTH = 32;

    private final String token;
    private final Environment environment;

    public InternalTokenValidator(@Value("${revocart.internal.token:}") String token, Environment environment) {
        this.token = token;
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        boolean localOrTest = false;
        for (String profile : environment.getActiveProfiles()) {
            if (profile.equalsIgnoreCase("local") || profile.equalsIgnoreCase("test")
                    || profile.equalsIgnoreCase("dev")) {
                localOrTest = true;
                break;
            }
        }
        if (localOrTest || environment.getActiveProfiles().length == 0) {
            return;
        }
        if (token == null || token.isBlank() || WEAK_DEFAULT.equals(token) || token.length() < MIN_LENGTH) {
            throw new IllegalStateException(
                    "REVOCART_INTERNAL_TOKEN must be set to a strong secret (at least 32 characters) in production.");
        }
    }
}