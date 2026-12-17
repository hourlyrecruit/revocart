package com.revocart.identity.security;

import com.revocart.identity.config.IdentityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    @Test
    void ephemeralKeysAllowedWhenNotRequired() {
        IdentityProperties properties = new IdentityProperties();
        Environment environment = new StandardEnvironment();
        JwtTokenProvider provider = new JwtTokenProvider(properties, environment);
        assertThat(provider.getPublicKey()).isNotNull();
    }

    @Test
    void failsFastWhenRequireConfiguredKeysTrue() {
        IdentityProperties properties = new IdentityProperties();
        properties.getJwt().setRequireConfiguredKeys(true);
        Environment environment = new StandardEnvironment();
        assertThatThrownBy(() -> new JwtTokenProvider(properties, environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT key pair is required");
    }

    @Test
    void failsFastWhenProductionProfileActive() {
        IdentityProperties properties = new IdentityProperties();
        StandardEnvironment environment = new StandardEnvironment();
        environment.setActiveProfiles("prod");
        assertThatThrownBy(() -> new JwtTokenProvider(properties, environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT key pair is required");
    }

}