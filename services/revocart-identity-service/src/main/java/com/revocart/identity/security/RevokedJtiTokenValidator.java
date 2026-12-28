package com.revocart.identity.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Rejects access tokens whose {@code jti} was revoked in Redis (for example by logout).
 */
@Component
public class RevokedJtiTokenValidator implements OAuth2TokenValidator<Jwt> {

    static final String INVALID_TOKEN_ERROR = "invalid_token";

    private final TokenRevocationService tokenRevocationService;

    public RevokedJtiTokenValidator(TokenRevocationService tokenRevocationService) {
        this.tokenRevocationService = tokenRevocationService;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String jti = jwt.getId();
        if (jti != null && !jti.isBlank() && tokenRevocationService.isJtiRevoked(jti)) {
            return failure("Token has been revoked.");
        }
        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(INVALID_TOKEN_ERROR, description, null));
    }
}
