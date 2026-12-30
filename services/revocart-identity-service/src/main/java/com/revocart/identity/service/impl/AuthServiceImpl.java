package com.revocart.identity.service.impl;

import com.revocart.identity.config.CorrelationIdFilter;
import com.revocart.identity.client.NotificationInternalClient;
import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.dto.request.LoginRequest;
import com.revocart.identity.dto.request.LogoutRequest;
import com.revocart.identity.dto.request.OtpRequest;
import com.revocart.identity.dto.request.OtpVerifyRequest;
import com.revocart.identity.dto.request.RefreshTokenRequest;
import com.revocart.identity.dto.request.RegisterRequest;
import com.revocart.identity.dto.response.AuthTokenResponse;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.dto.response.RegisterResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.OtpChannel;
import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpPurpose;
import com.revocart.identity.entity.RefreshSession;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserRole;
import com.revocart.identity.entity.PasswordHistory;
import com.revocart.identity.event.producer.OutboxService;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.OtpChallengeRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.RoleRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.repository.PasswordHistoryRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.security.JwtTokenProvider;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.AuthService;
import com.revocart.identity.service.MailService;
import com.revocart.identity.service.PasswordBreachService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.TokenHashUtil;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


@Service
public class AuthServiceImpl implements AuthService {

    private static final Set<String> BUYER_ALLOWED_PERMISSIONS = Set.of();

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final OtpChallengeRepository otpChallengeRepository;
    private final IdentityAuditLogRepository auditLogRepository;
    private final OutboxService outboxService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final IdentityProperties properties;
    private final PermissionGroupService permissionGroupService;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final PasswordBreachService passwordBreachService;
    private final TokenRevocationService tokenRevocationService;
    private final NotificationInternalClient notificationClient;
    private final MailService mailService;

    public AuthServiceImpl(UserAccountRepository userAccountRepository,
                           RoleRepository roleRepository,
                           UserRoleRepository userRoleRepository,
                           UserPermissionRepository userPermissionRepository,
                           RolePermissionRepository rolePermissionRepository,
                           RefreshSessionRepository refreshSessionRepository,
                           OtpChallengeRepository otpChallengeRepository,
                           IdentityAuditLogRepository auditLogRepository,
                           OutboxService outboxService,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider jwtTokenProvider,
                           IdentityProperties properties,
                           PermissionGroupService permissionGroupService,
                           PasswordHistoryRepository passwordHistoryRepository,
                           PasswordBreachService passwordBreachService,
                           TokenRevocationService tokenRevocationService,
                           NotificationInternalClient notificationClient,
                           MailService mailService) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.otpChallengeRepository = otpChallengeRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxService = outboxService;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.properties = properties;
        this.permissionGroupService = permissionGroupService;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.passwordBreachService = passwordBreachService;
        this.tokenRevocationService = tokenRevocationService;
        this.notificationClient = notificationClient;
        this.mailService = mailService;
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (request.requestedRole() == PublicRole.ADMIN) {
            throw new IdentityException(HttpStatus.FORBIDDEN, "IDENTITY_INVALID_ROLE_REQUEST",
                    "ADMIN role cannot be assigned via self-registration.");
        }

        String normalizedEmail = normalizeEmail(request.email());
        String normalizedPhone = normalizePhone(request.phone());
        if (normalizedEmail == null && normalizedPhone == null) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one of email or phone must be provided.");
        }

        if (normalizedEmail != null && userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_DUPLICATE_EMAIL_OR_PHONE",
                    "An account with this email already exists.");
        }
        if (normalizedPhone != null && userAccountRepository.existsByPhone(normalizedPhone)) {
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_DUPLICATE_EMAIL_OR_PHONE",
                    "An account with this phone number already exists.");
        }

        Role role = roleRepository.findByCode(request.requestedRole())
                .orElseThrow(() -> new IdentityException(HttpStatus.INTERNAL_SERVER_ERROR, "ROLE_NOT_FOUND",
                        "Requested public role is not configured."));

        validatePasswordPolicy(request.password());

        UserAccount user = new UserAccount();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(normalizedPhone);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setAccountStatus(AccountStatus.PENDING_VERIFICATION);
        user.setInternalStaff(false);
        user = userAccountRepository.save(user);

        PasswordHistory history = new PasswordHistory();
        history.setUserId(user.getId());
        history.setPasswordHash(user.getPasswordHash());
        passwordHistoryRepository.save(history);

        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(role.getId());
        userRole.setAssignedBy(user.getId());
        userRoleRepository.save(userRole);

        String target = normalizedPhone != null ? normalizedPhone : normalizedEmail;
        OtpChannel channel = normalizedPhone != null ? OtpChannel.SMS : OtpChannel.EMAIL;
        createOtpChallenge(user.getId(), target, channel, OtpPurpose.REGISTRATION);

        recordAudit(user.getId(), user.getId(), "USER_REGISTERED", Map.of("role", role.getCode().name()));
        outboxService.enqueue(
                OutboxService.TOPIC_ACCOUNT_STATUS,
                "UserAccountRegistered",
                user.getId().toString(),
                Map.of(
                        "userId", user.getId().toString(),
                        "role", role.getCode().name(),
                        "accountStatus", user.getAccountStatus().name()
                )
        );

        return new RegisterResponse(
                user.getId(),
                user.getAccountStatus(),
                List.of(role.getCode().name()),
                "Registration initiated. Please verify your account via OTP."
        );
    }

    @Override
    @Transactional
    public OtpRequestResponse requestOtp(OtpRequest request) {
        String target = normalizeIdentifier(request.target());
        Optional<UserAccount> userOpt = findByIdentifier(target);
        if (userOpt.isPresent()) {
            UserAccount user = userOpt.get();
            if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
                throw new IdentityException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_SUSPENDED", "Account is suspended.");
            }
            if (user.getAccountStatus() == AccountStatus.DEACTIVATED) {
                throw new IdentityException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_DEACTIVATED", "Account is deactivated.");
            }
        }

        Optional<OtpChallenge> latestChallenge = otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(target, request.purpose());
        if (latestChallenge.isPresent() && latestChallenge.get().getCreatedAt() != null
                && latestChallenge.get().getCreatedAt().plus(properties.getOtp().getResendCooldown()).isAfter(Instant.now())) {
            throw new IdentityException(HttpStatus.TOO_MANY_REQUESTS, "AUTH_OTP_RESEND_COOLDOWN",
                    "OTP was requested too recently. Please wait before requesting another code.");
        }

        OtpCreation otp = createOtpChallenge(
                userOpt.map(UserAccount::getId).orElse(null),
                target,
                request.channel(),
                request.purpose()
        );
        Instant expiresAt = otp.expiresAt();

        if (userOpt.isPresent()) {
            outboxService.enqueue(
                    OutboxService.TOPIC_ACCOUNT_STATUS,
                    "OtpRequested",
                    userOpt.get().getId().toString(),
                    Map.of(
                            "userId", userOpt.get().getId().toString(),
                            "channel", request.channel().name(),
                            "purpose", request.purpose().name()
                    )
            );
            boolean sms = request.channel() == OtpChannel.SMS || !target.contains("@");
            if (sms) {
                if (notificationClient != null) {
                    notificationClient.sendOtp(
                            userOpt.get().getId(),
                            target,
                            request.channel().name(),
                            request.purpose().name(),
                            otp.rawCode(),
                            properties.getOtp().getTtl().toMinutes()
                    );
                }
            } else if (mailService != null) {
                mailService.sendOtpEmail(
                        target,
                        otp.rawCode(),
                        properties.getOtp().getTtl().toMinutes()
                );
            }
        }

        return new OtpRequestResponse(
                target,
                expiresAt,
                "OTP challenge generated.",
                properties.getOtp().isExposeCode() ? otp.rawCode() : null
        );
    }

    @Override
    @Transactional(noRollbackFor = IdentityException.class)
    public AuthTokenResponse verifyOtp(OtpVerifyRequest request) {
        if (!isTokenIssuingPurpose(request.purpose())) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                    "OTP purpose is not valid for this operation.");
        }
        String target = normalizeIdentifier(request.target());
        OtpChallenge challenge = otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(target, request.purpose())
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
            throw new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                    "Invalid OTP code.");
        }

        challenge.setVerified(true);
        otpChallengeRepository.save(challenge);

        UserAccount user = findByIdentifier(target)
                .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "AUTH_OTP_INVALID_OR_EXPIRED",
                        "Associated user account not found."));

        if (user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            user.setAccountStatus(AccountStatus.ACTIVE);
            userAccountRepository.save(user);
            outboxService.enqueue(
                    OutboxService.TOPIC_ACCOUNT_STATUS,
                    "UserAccountStatusChanged",
                    user.getId().toString(),
                    Map.of(
                            "userId", user.getId().toString(),
                            "newStatus", AccountStatus.ACTIVE.name(),
                            "tokenVersion", user.getTokenVersion()
                    )
            );
        }

        assertActiveForAuth(user);
        recordAudit(user.getId(), user.getId(), "OTP_VERIFIED", Map.of("purpose", request.purpose().name()));
        return issueTokenBundle(user, UUID.randomUUID(), request.deviceInfo());
    }

    @Override
    @Transactional(noRollbackFor = IdentityException.class)
    public AuthTokenResponse login(LoginRequest request) {
        UserAccount user = findByIdentifier(request.identifier().trim())
                .orElseThrow(() -> new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_CREDENTIALS",
                        "Email or password is incorrect."));

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            recordAudit(null, user.getId(), "LOGIN_FAILED", Map.of("reason", "ACCOUNT_LOCKED"));
            throw new IdentityException(HttpStatus.LOCKED, "AUTH_ACCOUNT_LOCKED",
                    "Too many failed sign-in tries. Try again in 15 minutes or reset your password.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int count = user.getFailedLoginCount() + 1;
            user.setFailedLoginCount(count);
            if (count >= 5) {
                user.setLockedUntil(Instant.now().plusSeconds(15 * 60));
                user.setFailedLoginCount(0);
            }
            userAccountRepository.save(user);
            recordAudit(null, user.getId(), "LOGIN_FAILED", Map.of("reason", "INVALID_PASSWORD"));
            throw new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_CREDENTIALS",
                    "Email or password is incorrect.");
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userAccountRepository.save(user);

        assertActiveForAuth(user);

        recordAudit(user.getId(), user.getId(), "USER_LOGIN", Map.of());
        return issueTokenBundle(user, UUID.randomUUID(), request.deviceInfo());
    }

    @Override
    @Transactional(noRollbackFor = IdentityException.class)
    public AuthTokenResponse refresh(RefreshTokenRequest request) {
        String tokenHash = TokenHashUtil.sha256Hex(request.refreshToken());
        RefreshSession session = refreshSessionRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_REFRESH_TOKEN",
                        "Invalid refresh token."));

        if (session.isRevoked()) {
            refreshSessionRepository.revokeFamily(session.getFamilyId(), Instant.now());
            recordAudit(session.getUserId(), session.getUserId(), "REFRESH_TOKEN_REUSE_DETECTED",
                    Map.of("familyId", session.getFamilyId().toString()));
            throw new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_TOKEN_REUSE_DETECTED",
                    "Refresh token reuse detected. All sessions in this family have been revoked.");
        }

        if (session.getExpiresAt().isBefore(Instant.now())) {
            session.setRevoked(true);
            session.setRevokedAt(Instant.now());
            refreshSessionRepository.save(session);
            throw new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_REFRESH_TOKEN",
                    "Refresh token has expired.");
        }

        UserAccount user = userAccountRepository.findById(session.getUserId())
                .orElseThrow(() -> new IdentityException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_REFRESH_TOKEN",
                        "Account not found."));
        assertActiveForAuth(user);

        session.setRevoked(true);
        session.setRevokedAt(Instant.now());
        refreshSessionRepository.save(session);

        return issueTokenBundle(user, session.getFamilyId(), request.deviceInfo());
    }

    @Override
    @Transactional
    public void logout(UUID userId, String accessTokenJti, Instant accessTokenExpiresAt, LogoutRequest request) {
        Instant now = Instant.now();
        if (accessTokenJti != null && !accessTokenJti.isBlank() && accessTokenExpiresAt != null) {
            long ttlSeconds = java.time.Duration.between(now, accessTokenExpiresAt).getSeconds();
            if (tokenRevocationService != null) {
                tokenRevocationService.revokeJti(accessTokenJti, ttlSeconds);
            }
        }
        if (request != null && request.revokeAllSessions()) {
            refreshSessionRepository.revokeAllForUser(userId, now);
            recordAudit(userId, userId, "LOGOUT_ALL_SESSIONS", Map.of());
            return;
        }

        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String hash = TokenHashUtil.sha256Hex(request.refreshToken());
            refreshSessionRepository.findByTokenHash(hash)
                    .filter(session -> session.getUserId().equals(userId))
                    .ifPresent(session -> {
                        session.setRevoked(true);
                        session.setRevokedAt(now);
                        refreshSessionRepository.save(session);
                    });
        }
        recordAudit(userId, userId, "USER_LOGOUT", Map.of());
    }

    private boolean isTokenIssuingPurpose(OtpPurpose purpose) {
        return purpose == OtpPurpose.REGISTRATION || purpose == OtpPurpose.LOGIN;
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

    private AuthTokenResponse issueTokenBundle(UserAccount user, UUID familyId, String deviceInfo) {
        List<UserRole> assignments = userRoleRepository.findByUserIdWithRole(user.getId());
        List<String> roles = assignments.stream()
                .map(ur -> ur.getRole().getCode().name())
                .distinct()
                .sorted()
                .toList();

        // Effective permissions combine role defaults, permission groups, and direct user overrides (deny handled upstream).
        // The client never supplies these; identity is the sole authority.
        List<String> permissions = permissionGroupService.effectivePermissions(user.getId()).stream()
                .distinct()
                .sorted()
                .toList();

        // Buyers must never hold admin or staff permissions, even if stale grants exist in the database.
        boolean buyerAccount = roles.contains(PublicRole.BUYER.name()) && !roles.contains(PublicRole.ADMIN.name());
        if (buyerAccount) {
            permissions = permissions.stream()
                    .filter(BUYER_ALLOWED_PERMISSIONS::contains)
                    .sorted()
                    .toList();
        }

        String accessToken = jwtTokenProvider.issueAccessToken(user, roles, permissions);
        String rawRefreshToken = TokenHashUtil.generateOpaqueToken();

        RefreshSession refreshSession = new RefreshSession();
        refreshSession.setUserId(user.getId());
        refreshSession.setTokenHash(TokenHashUtil.sha256Hex(rawRefreshToken));
        refreshSession.setFamilyId(familyId);
        refreshSession.setRevoked(false);
        refreshSession.setDeviceInfo(deviceInfo);
        refreshSession.setExpiresAt(Instant.now().plus(properties.getJwt().getRefreshTokenTtl()));
        refreshSessionRepository.save(refreshSession);

        if (tokenRevocationService != null) {
            tokenRevocationService.publishTokenVersion(user.getId(), user.getTokenVersion());
        }

        return new AuthTokenResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtTokenProvider.getAccessTokenTtlSeconds(),
                new AuthTokenResponse.UserSummary(user.getId(), roles, user.isInternalStaff())
        );
    }

    private OtpCreation createOtpChallenge(UUID userId, String target, OtpChannel channel, OtpPurpose purpose) {
        String rawOtp = TokenHashUtil.generateSixDigitOtp();
        Instant expiresAt = Instant.now().plus(properties.getOtp().getTtl());

        OtpChallenge challenge = new OtpChallenge();
        challenge.setUserId(userId);
        challenge.setTarget(target);
        challenge.setChannel(channel);
        challenge.setPurpose(purpose);
        challenge.setOtpHash(passwordEncoder.encode(rawOtp));
        challenge.setExpiresAt(expiresAt);
        otpChallengeRepository.save(challenge);
        return new OtpCreation(rawOtp, expiresAt);
    }

    private record OtpCreation(String rawCode, Instant expiresAt) {
    }

    private Optional<UserAccount> findByIdentifier(String identifier) {
        if (identifier.contains("@")) {
            return userAccountRepository.findByEmailIgnoreCase(normalizeEmail(identifier));
        }
        return userAccountRepository.findByPhone(normalizePhone(identifier));
    }

    private void assertActiveForAuth(UserAccount user) {
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            throw new IdentityException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_SUSPENDED", "Account is suspended.");
        }
        if (user.getAccountStatus() == AccountStatus.DEACTIVATED) {
            throw new IdentityException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_DEACTIVATED", "Account is deactivated.");
        }
        if (user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            throw new IdentityException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_NOT_VERIFIED",
                    "Email verification is pending. Verify your email before signing in.");
        }
    }

    private void recordAudit(UUID actorId, UUID targetUserId, String action, Map<String, Object> metadata) {
        IdentityAuditLog audit = new IdentityAuditLog();
        audit.setActorId(actorId);
        audit.setTargetUserId(targetUserId);
        audit.setAction(action);
        audit.setMetadata(metadata);
        audit.setCorrelationId(MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY));
        auditLogRepository.save(audit);
    }

    private String normalizeIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return "";
        }
        String trimmed = identifier.trim();
        if (trimmed.contains("@")) {
            return normalizeEmail(trimmed);
        }
        return normalizePhone(trimmed);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase();
    }

    private String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.trim().replaceAll("[^0-9+]", "");
        if (trimmed.startsWith("+")) {
            return trimmed;
        }
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            return "+91" + digits;
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return "+" + digits;
        }
        return trimmed;
    }
}
