package com.revocart.identity.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RevokedJtiTokenValidatorTest {

    @Mock
    private TokenRevocationService tokenRevocationService;

    private RevokedJtiTokenValidator validator;

    @BeforeEach
    void setUp() {
        validator = new RevokedJtiTokenValidator(tokenRevocationService);
    }

    @Test
    void revokedJtiIsRejected() {
        when(tokenRevocationService.isJtiRevoked("jti-1")).thenReturn(true);

        OAuth2TokenValidatorResult result = validator.validate(token("jti-1"));

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).first()
                .extracting(error -> error.getDescription())
                .isEqualTo("Token has been revoked.");
    }

    @Test
    void activeJtiPasses() {
        when(tokenRevocationService.isJtiRevoked("jti-2")).thenReturn(false);

        assertThat(validator.validate(token("jti-2")).hasErrors()).isFalse();
    }

    @Test
    void tokenWithoutJtiPasses() {
        assertThat(validator.validate(token(null)).hasErrors()).isFalse();
    }

    private Jwt token(String jti) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("user-1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        if (jti != null) {
            builder.claim("jti", jti);
        }
        return builder.build();
    }
}
