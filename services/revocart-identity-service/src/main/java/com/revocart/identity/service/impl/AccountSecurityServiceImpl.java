package com.revocart.identity.service.impl;

import com.revocart.identity.client.NotificationInternalClient;
import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpChannel;
import com.revocart.identity.entity.OtpPurpose;
import com.revocart.identity.entity.PasswordHistory;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.OtpChallengeRepository;
import com.revocart.identity.repository.PasswordHistoryRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.service.AccountSecurityService;
import com.revocart.identity.service.PasswordBreachService;
import com.revocart.identity.service.TokenHashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountSecurityServiceImpl implements AccountSecurityService {

    private static final Logger log = LoggerFactory.getLogger(AccountSecurityServiceImpl.class);

    private final UserAccountRepository userAccountRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final OtpChallengeRepository otpChallengeRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordBreachService passwordBreachService;
    private final boolean exposeCode;
    private final NotificationInternalClient notificationClient;
    private final IdentityProperties properties;
    private final RefreshSessionRepository refreshSessionRepository;
    private final TokenRevocationService tokenRevocationService;

    public AccountSecurityServiceImpl(UserAccountRepository userAccountRepository,
                                      PasswordHistoryRepository passwordHistoryRepository,
                                      OtpChallengeRepository otpChallengeRepository,
                                      PasswordEncoder passwordEncoder,
                                      PasswordBreachService passwordBreachService,
                                      NotificationInternalClient notificationClient,
                                      IdentityProperties properties,
                                      RefreshSessionRepository refreshSessionRepository,
                                      TokenRevocationService tokenRevocationService,
                                      @Value("${revocart.identity.otp.expose-code:false}") boolean exposeCode) {
        this.userAccountRepository = userAccountRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.otpChallengeRepository = otpChallengeRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordBreachService = passwordBreachService;
        this.notificationClient = notificationClient;
        this.properties = properties;
        this.refreshSessionRepository = refreshSessionRepository;
        this.tokenRevocationService = tokenRevocationService;
        this.exposeCode = exposeCode;
    }

    @Override
    @Transactional
    public OtpRequestResponse requestPasswordReset(PasswordResetRequest request) {
        String target = request.email().trim();
        Optional<UserAccount> userOpt = userAccountRepository.findByEmailIgnoreCase(target);
        if (userOpt.isEmpty()) {
            return new OtpRequestResponse(target, null, "If the account exists, a reset code was sent.", null);
        }
        UserAccount user = userOpt.get();
        if (user.getAccountStatus() == AccountStatus.SUSPENDED || user.getAccountStatus() == AccountStatus.DEACTIVATED) {
            return new OtpRequestResponse(target, null, "If the account exists, a reset code was sent.", null);
        }

        String rawOtp = TokenHashUtil.generateSixDigitOtp();
        Instant expiresAt = Instant.now().plus(Duration.ofMinutes(15));

        OtpChallenge challenge = new OtpChallenge();
        challenge.setUserId(user.getId());
        challenge.setTarget(target);
        challenge.setChannel(OtpChannel.EMAIL);
        challenge.setPurpose(OtpPurpose.PASSWORD_RESET);
        challenge.setOtpHash(passwordEncoder.encode(rawOtp));
        challenge.setExpiresAt(expiresAt);
        otpChallengeRepository.save(challenge);

        notificationClient.sendPasswordResetOtp(user.getId(), target, rawOtp);
        if (exposeCode) {
            log.debug("Password reset OTP generated for {} (dev only); raw code omitted", target);
        }
        return new OtpRequestResponse(
                target,
                expiresAt,
                "If the account exists, a reset code was sent.",
                exposeCode ? rawOtp : null
        );
    }

    @Override
    @Transactional(noRollbackFor = IdentityException.class)
    public void confirmPasswordReset(PasswordResetConfirmRequest request) {
        String target = request.target().trim();
        OtpChallenge challenge = otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(target, OtpPurpose.PASSWORD_RESET)
                .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                        "OTP challenge is invalid or expired."));

        if (challenge.getExpiresAt().isBefore(Instant.now())
                || challenge.getAttempts() >= properties.getOtp().getMaxAttempts()) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                    "OTP challenge has expired or exceeded maximum attempts.");
        }

        if (!passwordEncoder.matches(request.otpCode(), challenge.getOtpHash())) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            otpChallengeRepository.save(challenge);
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED", "Invalid OTP code.");
        }

        challenge.setVerified(true);
        otpChallengeRepository.save(challenge);

        UserAccount user = userAccountRepository.findByEmailIgnoreCase(target)
                .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "USER_NOT_FOUND", "User not found."));

        validatePasswordPolicy(request.newPassword());

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_PASSWORD_REUSED",
                    "New password must not reuse a recent password.");
        }

        List<PasswordHistory> recent = passwordHistoryRepository
                .findTop5ByUserIdOrderByCreatedAtDesc(user.getId());
        int checked = 0;
        for (PasswordHistory ph : recent) {
            if (checked >= 5) break;
            if (passwordEncoder.matches(request.newPassword(), ph.getPasswordHash())) {
                throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_PASSWORD_REUSED",
                        "New password must not reuse a recent password.");
            }
            checked++;
        }

        String newPasswordHash = passwordEncoder.encode(request.newPassword());
        PasswordHistory history = new PasswordHistory();
        history.setUserId(user.getId());
        history.setPasswordHash(newPasswordHash);
        passwordHistoryRepository.save(history);

        user.setPasswordHash(newPasswordHash);
        user.setPasswordChangedAt(Instant.now());
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userAccountRepository.save(user);

        refreshSessionRepository.revokeAllForUser(user.getId(), Instant.now());
        if (tokenRevocationService != null) {
            tokenRevocationService.publishTokenVersion(user.getId(), user.getTokenVersion());
        }
    }

    @Override
    @Transactional
    public void adminUnlock(UUID targetUserId) {
        UserAccount user = userAccountRepository.findById(targetUserId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userAccountRepository.save(user);
    }

    private void validatePasswordPolicy(String password) {
        if (password == null || password.length() < 12) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_WEAK_PASSWORD",
                    "Password must be at least 12 characters.");
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSymbol = password.chars().anyMatch(c -> !Character.isLetterOrDigit(c));
        if (!(hasUpper && hasLower && hasDigit && hasSymbol)) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_WEAK_PASSWORD",
                    "Password must include upper, lower, digit, and symbol.");
        }
        if (passwordBreachService.isBreached(password)) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_BREACHED_PASSWORD",
                    "Password has appeared in a known data breach. Choose a different password.");
        }
    }
}
