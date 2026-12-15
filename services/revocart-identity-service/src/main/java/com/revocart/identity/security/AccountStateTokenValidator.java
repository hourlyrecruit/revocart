package com.revocart.identity.security;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.repository.UserAccountRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Rejects access tokens that no longer match the current account state.
 * A status change or a permission change increments {@code token_version}, so every token
 * issued before that change fails validation immediately instead of living out its TTL.
 */
@Component
public class AccountStateTokenValidator implements OAuth2TokenValidator<Jwt> {

    static final String INVALID_ACCOUNT_ERROR = "invalid_token";

    private final UserAccountRepository userAccountRepository;

    public AccountStateTokenValidator(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return failure("Token subject is not a valid user identifier.");
        }

        UserAccount user = userAccountRepository.findById(userId).orElse(null);
        if (user == null) {
            return failure("Account no longer exists.");
        }
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            return failure("Account is not active.");
        }

        Number tokenVersion = jwt.getClaim("tokenVersion");
        if (tokenVersion == null || tokenVersion.intValue() != user.getTokenVersion()) {
            return failure("Token has been revoked.");
        }
        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(INVALID_ACCOUNT_ERROR, description, null));
    }
}
