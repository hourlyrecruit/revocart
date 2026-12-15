package com.revocart.pricingcheckout.security;

import com.revocart.pricingcheckout.exception.ServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CallerIdentity {
    public UUID userId(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new ServiceException(org.springframework.http.HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "A valid JWT is required.");
        }
        String identifier = jwtAuth.getToken().getClaimAsString("userId");
        if (identifier == null || identifier.isBlank()) identifier = jwtAuth.getToken().getClaimAsString("user_id");
        if (identifier == null || identifier.isBlank()) identifier = jwtAuth.getToken().getSubject();
        try {
            return UUID.fromString(identifier);
        } catch (RuntimeException ex) {
            throw new ServiceException(org.springframework.http.HttpStatus.UNAUTHORIZED, "INVALID_IDENTITY", "JWT does not contain a valid user identifier.");
        }
    }
}
