package com.revocart.identity.service.impl;

import com.revocart.identity.dto.request.MfaDisableRequest;
import com.revocart.identity.dto.request.MfaVerifyRequest;
import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.request.RecoveryCodeUseRequest;
import com.revocart.identity.dto.response.MfaSetupResponse;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpChannel;
import com.revocart.identity.entity.OtpPurpose;
import com.revocart.identity.entity.PasswordHistory;
import com.revocart.identity.entity.RecoveryCode;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserMfaSecret;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.OtpChallengeRepository;
import com.revocart.identity.repository.PasswordHistoryRepository;
import com.revocart.identity.repository.RecoveryCodeRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserMfaSecretRepository;
import com.revocart.identity.service.MfaManagementService;
import com.revocart.identity.service.MfaService;
import com.revocart.identity.client.NotificationInternalClient;
import com.revocart.identity.service.PasswordBreachService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MfaManagementServiceImpl implements MfaManagementService {

    private static final int RECOVERY_CODE_COUNT = 10;

    private final UserAccountRepository userAccountRepository;
    private final UserMfaSecretRepository userMfaSecretRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final OtpChallengeRepository otpChallengeRepository;
    private final MfaService mfaService;
    private final PasswordEncoder passwordEncoder;
    private static final Logger log = LoggerFactory.getLogger(MfaManagementServiceImpl.class);

    private final PasswordBreachService passwordBreachService;
    private final boolean exposeCode;
    private final NotificationInternalClient notificationClient;

    public MfaManagementServiceImpl(UserAccountRepository userAccountRepository,
                                    UserMfaSecretRepository userMfaSecretRepository,
                                    RecoveryCodeRepository recoveryCodeRepository,
                                    PasswordHistoryRepository passwordHistoryRepository,
                                    OtpChallengeRepository otpChallengeRepository,
                                    MfaService mfaService,
                                    PasswordEncoder passwordEncoder,
                                    PasswordBreachService passwordBreachService,
                                    NotificationInternalClient notificationClient,
                                    @org.springframework.beans.factory.annotation.Value(
                                            "${revocart.identity.otp.expose-code:false}") boolean exposeCode) {
        this.userAccountRepository = userAccountRepository;
        this.userMfaSecretRepository = userMfaSecretRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.otpChallengeRepository = otpChallengeRepository;
        this.mfaService = mfaService;
        this.passwordEncoder = passwordEncoder;
        this.passwordBreachService = passwordBreachService;
        this.notificationClient = notificationClient;
        this.exposeCode = exposeCode;
    }

    @Override
    @Transactional
    public MfaSetupResponse setupMfa(UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (user.isMfaEnabled()) {
            throw new IdentityException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "MFA is already enabled.");
        }

        userMfaSecretRepository.findById(userId).ifPresent(userMfaSecretRepository::delete);

        String secret = mfaService.generateSecret();
        UserMfaSecret mfaSecret = new UserMfaSecret();
        mfaSecret.setUserId(userId);
        mfaSecret.setSecret(secret);
        mfaSecret.setVerified(false);
        userMfaSecretRepository.save(mfaSecret);

        String provisioningUri = "otpauth://totp/RevoCart:" + user.getEmail()
                + "?secret=" + secret + "&issuer=RevoCart&digits=6&period=30";

        return new MfaSetupResponse(secret, provisioningUri, List.of());
    }

    @Override
    @Transactional
    public void verifyMfa(UUID userId, MfaVerifyRequest request) {
        UserMfaSecret mfaSecret = userMfaSecretRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "MFA_NOT_SETUP",
                        "MFA setup has not been initiated."));

        if (mfaSecret.isVerified()) {
            throw new IdentityException(HttpStatus.CONFLICT, "MFA_ALREADY_VERIFIED", "MFA is already verified.");
        }

        if (!mfaService.verifyCode(mfaSecret.getSecret(), request.code())) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "MFA_INVALID_CODE", "Invalid MFA code.");
        }

        mfaSecret.setVerified(true);
        userMfaSecretRepository.save(mfaSecret);

        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
        user.setMfaEnabled(true);
        user.setMfaSecret(mfaSecret.getSecret());
        userAccountRepository.save(user);

        List<String> rawCodes = mfaService.generateRecoveryCodes(RECOVERY_CODE_COUNT);
        recoveryCodeRepository.findByUserIdAndUsedFalse(userId).forEach(recoveryCodeRepository::delete);
        for (String rawCode : rawCodes) {
            RecoveryCode rc = new RecoveryCode();
            rc.setUserId(userId);
            rc.setCodeHash(mfaService.hashRecoveryCode(rawCode));
            rc.setUsed(false);
            recoveryCodeRepository.save(rc);
        }
    }

    @Override
    @Transactional
    public void disableMfa(UUID userId, MfaDisableRequest request) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!user.isMfaEnabled()) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "MFA_NOT_ENABLED", "MFA is not enabled.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new IdentityException(HttpStatus.UNAUTHORIZED, "INVALID_PASSWORD", "Invalid password.");
        }

        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        userAccountRepository.save(user);

        userMfaSecretRepository.findById(userId).ifPresent(userMfaSecretRepository::delete);
        recoveryCodeRepository.findByUserIdAndUsedFalse(userId).forEach(recoveryCodeRepository::delete);
    }

    @Override
    @Transactional
    public void useRecoveryCode(UUID userId, RecoveryCodeUseRequest request) {
        List<RecoveryCode> codes = recoveryCodeRepository.findByUserIdAndUsedFalse(userId);
        for (RecoveryCode rc : codes) {
            if (mfaService.verifyRecoveryCode(request.code(), rc.getCodeHash())) {
                rc.setUsed(true);
                rc.setUsedAt(Instant.now());
                recoveryCodeRepository.save(rc);
                return;
            }
        }
        throw new IdentityException(HttpStatus.BAD_REQUEST, "INVALID_RECOVERY_CODE", "Invalid or already used recovery code.");
    }

    @Override
    @Transactional
    public OtpRequestResponse requestPasswordReset(PasswordResetRequest request) {
        String target = request.email().trim();
        Optional<UserAccount> userOpt = userAccountRepository.findByEmailIgnoreCase(target);
        if (userOpt.isEmpty()) {
            // Don't leak whether email exists
            return new OtpRequestResponse(target, null, "If the account exists, a reset code was sent.", null);
        }
        UserAccount user = userOpt.get();
        if (user.getAccountStatus() == AccountStatus.SUSPENDED || user.getAccountStatus() == AccountStatus.DEACTIVATED) {
            return new OtpRequestResponse(target, null, "If the account exists, a reset code was sent.", null);
        }

        // Create OTP challenge for password reset
        String rawOtp = com.revocart.identity.service.TokenHashUtil.generateSixDigitOtp();
        Instant expiresAt = Instant.now().plus(java.time.Duration.ofMinutes(15));

        OtpChallenge challenge = new OtpChallenge();
        challenge.setUserId(user.getId());
        challenge.setTarget(target);
        challenge.setChannel(OtpChannel.EMAIL);
        challenge.setPurpose(OtpPurpose.PASSWORD_RESET);
        challenge.setOtpHash(passwordEncoder.encode(rawOtp));
        challenge.setExpiresAt(expiresAt);
        otpChallengeRepository.save(challenge);

        // Deliver the OTP via the notification adapter (email). Degrades gracefully if unavailable.
        notificationClient.sendPasswordResetOtp(user.getId(), target, rawOtp);
        if (exposeCode) {
            log.debug("Password reset OTP for {} (dev only): {}", target, rawOtp);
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

        if (challenge.getExpiresAt().isBefore(Instant.now())) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                    "OTP challenge has expired.");
        }

        if (!passwordEncoder.matches(request.otpCode(), challenge.getOtpHash())) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED", "Invalid OTP code.");
        }

        challenge.setVerified(true);
        otpChallengeRepository.save(challenge);

        UserAccount user = userAccountRepository.findByEmailIgnoreCase(target)
                .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "USER_NOT_FOUND", "User not found."));

        validatePasswordPolicy(request.newPassword());

        // History check: new password must not reuse last 5 passwords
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

        // Save old password to history
        PasswordHistory history = new PasswordHistory();
        history.setUserId(user.getId());
        history.setPasswordHash(user.getPasswordHash());
        passwordHistoryRepository.save(history);

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userAccountRepository.save(user);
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