package com.revocart.identity.security;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountStateTokenValidatorTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    private AccountStateTokenValidator validator;

    @BeforeEach
    void setUp() {
        validator = new AccountStateTokenValidator(userAccountRepository);
    }

    @Test
    void activeAccountWithCurrentTokenVersionPasses() {
        UserAccount user = user(AccountStatus.ACTIVE, 2);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThat(validator.validate(token(user.getId(), 2)).hasErrors()).isFalse();
    }

    @Test
    void suspendedAccountIsRejected() {
        UserAccount user = user(AccountStatus.SUSPENDED, 1);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        OAuth2TokenValidatorResult result = validator.validate(token(user.getId(), 1));

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).first()
                .extracting(error -> error.getErrorCode())
                .isEqualTo(AccountStateTokenValidator.INVALID_ACCOUNT_ERROR);
    }

    @Test
    void staleTokenVersionIsRejectedAfterPermissionChange() {
        UserAccount user = user(AccountStatus.ACTIVE, 3);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        OAuth2TokenValidatorResult result = validator.validate(token(user.getId(), 2));

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).first()
                .extracting(error -> error.getDescription())
                .isEqualTo("Token has been revoked.");
    }

    @Test
    void tokenWithoutVersionClaimIsRejected() {
        UserAccount user = user(AccountStatus.ACTIVE, 0);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(user.getId().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void unknownAccountIsRejected() {
        UUID userId = UUID.randomUUID();
        when(userAccountRepository.findById(userId)).thenReturn(Optional.empty());

        assertThat(validator.validate(token(userId, 0)).hasErrors()).isTrue();
    }

    @Test
    void nonUuidSubjectIsRejected() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("not-a-uuid")
                .claim("tokenVersion", 0)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    private Jwt token(UUID userId, int tokenVersion) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(userId.toString())
                .claim("tokenVersion", tokenVersion)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }

    private UserAccount user(AccountStatus status, int tokenVersion) {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        user.setFullName("Aarav Sharma");
        user.setEmail("aarav@example.com");
        user.setPasswordHash("stored-hash");
        user.setAccountStatus(status);
        user.setTokenVersion(tokenVersion);
        return user;
    }
}
