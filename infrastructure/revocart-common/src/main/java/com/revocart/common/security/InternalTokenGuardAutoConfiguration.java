package com.revocart.common.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Stops a production start-up that still uses the public default internal token.
 * Other profiles keep working and only log a warning.
 */
@AutoConfiguration
public class InternalTokenGuardAutoConfiguration {

    static final String DEFAULT_TOKEN = "revocart-local-internal-token";

    private static final Logger log = LoggerFactory.getLogger(InternalTokenGuardAutoConfiguration.class);

    @Bean
    InitializingBean internalTokenGuard(Environment environment) {
        return () -> {
            String token = environment.getProperty("revocart.internal.token", DEFAULT_TOKEN);
            if (!token.isBlank() && !DEFAULT_TOKEN.equals(token)) {
                return;
            }
            if (environment.acceptsProfiles(Profiles.of("prod", "production"))) {
                throw new IllegalStateException(
                        "REVOCART_INTERNAL_TOKEN must be set to a private value in production.");
            }
            log.warn("Using the default or a blank internal token. Set REVOCART_INTERNAL_TOKEN before deploying.");
        };
    }
}
