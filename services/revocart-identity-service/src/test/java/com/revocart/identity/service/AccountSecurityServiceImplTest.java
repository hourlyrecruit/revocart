package com.revocart.identity.service;

import com.revocart.identity.client.NotificationInternalClient;
import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpPurpose;
import com.revocart.identity.entity.PasswordHistory;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.OtpChallengeRepository;
import com.revocart.identity.repository.PasswordHistoryRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.service.impl.AccountSecurityServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountSecurityServiceImplTest {

    private static final String EMAIL = "buyer@example.com";
    private static final String NEW_PASSWORD = "NewPassword!456";

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private PasswordHistoryRepository passwordHistoryRepository;
    @Mock
    private OtpChallengeRepository otpChallengeRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PasswordBreachService passwordBreachService;
    @Mock
    private NotificationInternalClient notificationClient;
    @Mock
    private RefreshSessionRepository refreshSessionRepository;
    @Mock
    private TokenRevocationService tokenRevocationService;

    private AccountSecurityServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AccountSecurityServiceImpl(
                userAccountRepository,
                passwordHistoryRepository,
                otpChallengeRepository,
                passwordEncoder,
                passwordBreachService,
                notificationClient,
                new IdentityProperties(),
                refreshSessionRepository,
                tokenRevocationService,
                false
        );
        when(passwordBreachService.isBreached(anyString())).thenReturn(false);
    }

    @Test
    void wrongOtpIncrementsAttemptsAndSavesChallenge() {
        OtpChallenge challenge = challenge(1);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("000000", "otp-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "000000", NEW_PASSWORD)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED");
                });

        assertThat(challenge.getAttempts()).isEqualTo(2);
        verify(otpChallengeRepository).save(challenge);
        verify(refreshSessionRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void exhaustedOtpChallengeIsRejectedBeforeCheckingCode() {
        OtpChallenge challenge = challenge(5);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "123456", NEW_PASSWORD)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED");
                });

        verify(otpChallengeRepository, never()).save(any());
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void successfulResetStoresNewHashRevokesSessionsAndPublishesTokenVersion() {
        UserAccount user = user("current-hash");
        OtpChallenge challenge = challenge(0);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(NEW_PASSWORD, "current-hash")).thenReturn(false);
        when(passwordEncoder.matches(NEW_PASSWORD, "old-hash")).thenReturn(false);
        when(passwordHistoryRepository.findTop5ByUserIdOrderByCreatedAtDesc(user.getId()))
                .thenReturn(List.of(history("old-hash")));
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("new-hash");

        service.confirmPasswordReset(new PasswordResetConfirmRequest(EMAIL, "123456", NEW_PASSWORD));

        assertThat(challenge.isVerified()).isTrue();
        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        assertThat(user.getTokenVersion()).isEqualTo(3);
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getPasswordChangedAt()).isNotNull();

        ArgumentCaptor<PasswordHistory> historyCaptor = ArgumentCaptor.forClass(PasswordHistory.class);
        verify(passwordHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getUserId()).isEqualTo(user.getId());
        assertThat(historyCaptor.getValue().getPasswordHash()).isEqualTo("new-hash");

        verify(refreshSessionRepository).revokeAllForUser(eq(user.getId()), any(Instant.class));
        verify(tokenRevocationService).publishTokenVersion(user.getId(), 3);
    }

    @Test
    void resetRejectsCurrentPasswordReuse() {
        UserAccount user = user("current-hash");
        OtpChallenge challenge = challenge(0);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(NEW_PASSWORD, "current-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "123456", NEW_PASSWORD)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_PASSWORD_REUSED");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        verify(passwordHistoryRepository, never()).save(any());
        verify(refreshSessionRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void resetRejectsRecentPasswordReuse() {
        UserAccount user = user("current-hash");
        OtpChallenge challenge = challenge(0);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(NEW_PASSWORD, "current-hash")).thenReturn(false);
        when(passwordEncoder.matches(NEW_PASSWORD, "old-hash")).thenReturn(true);
        when(passwordHistoryRepository.findTop5ByUserIdOrderByCreatedAtDesc(user.getId()))
                .thenReturn(List.of(history("old-hash")));

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "123456", NEW_PASSWORD)))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("IDENTITY_PASSWORD_REUSED"));

        verify(passwordHistoryRepository, never()).save(any());
    }

    @Test
    void resetEnforcesPasswordComplexityPolicy() {
        UserAccount user = user("current-hash");
        OtpChallenge challenge = challenge(0);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "123456", "weakpass")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_WEAK_PASSWORD");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });

        verify(passwordHistoryRepository, never()).save(any());
    }

    @Test
    void resetRejectsBreachedPassword() {
        UserAccount user = user("current-hash");
        OtpChallenge challenge = challenge(0);
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        EMAIL, OtpPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(passwordBreachService.isBreached(NEW_PASSWORD)).thenReturn(true);

        assertThatThrownBy(() -> service.confirmPasswordReset(
                new PasswordResetConfirmRequest(EMAIL, "123456", NEW_PASSWORD)))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("IDENTITY_BREACHED_PASSWORD"));

        verify(passwordHistoryRepository, never()).save(any());
    }

    private OtpChallenge challenge(int attempts) {
        OtpChallenge challenge = new OtpChallenge();
        challenge.setTarget(EMAIL);
        challenge.setPurpose(OtpPurpose.PASSWORD_RESET);
        challenge.setOtpHash("otp-hash");
        challenge.setAttempts(attempts);
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        return challenge;
    }

    private UserAccount user(String passwordHash) {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        user.setFullName("Buyer One");
        user.setEmail(EMAIL);
        user.setPasswordHash(passwordHash);
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setTokenVersion(2);
        return user;
    }

    private PasswordHistory history(String passwordHash) {
        PasswordHistory history = new PasswordHistory();
        history.setUserId(UUID.randomUUID());
        history.setPasswordHash(passwordHash);
        return history;
    }
}
