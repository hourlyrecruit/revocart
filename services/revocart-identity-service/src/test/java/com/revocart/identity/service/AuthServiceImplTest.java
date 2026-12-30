package com.revocart.identity.service;

import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.dto.request.LoginRequest;
import com.revocart.identity.dto.request.LogoutRequest;
import com.revocart.identity.dto.request.RefreshTokenRequest;
import com.revocart.identity.dto.request.RegisterRequest;
import com.revocart.identity.dto.response.AuthTokenResponse;
import com.revocart.identity.dto.response.RegisterResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpPurpose;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.RefreshSession;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserPermission;
import com.revocart.identity.entity.UserRole;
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
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.PasswordBreachService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.impl.AuthServiceImpl;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceImplTest {

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private UserPermissionRepository userPermissionRepository;
    @Mock
    private RolePermissionRepository rolePermissionRepository;
    @Mock
    private RefreshSessionRepository refreshSessionRepository;
    @Mock
    private OtpChallengeRepository otpChallengeRepository;
    @Mock
    private IdentityAuditLogRepository auditLogRepository;
    @Mock
    private OutboxService outboxService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private PermissionGroupService permissionGroupService;
    @Mock
    private PasswordHistoryRepository passwordHistoryRepository;
    @Mock
    private PasswordBreachService passwordBreachService;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userAccountRepository,
                roleRepository,
                userRoleRepository,
                userPermissionRepository,
                rolePermissionRepository,
                refreshSessionRepository,
                otpChallengeRepository,
                auditLogRepository,
                outboxService,
                passwordEncoder,
                jwtTokenProvider,
                new IdentityProperties(),
                permissionGroupService,
                passwordHistoryRepository,
                passwordBreachService,
                null,
                null,
                null
        );

        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            return saved;
        });
        when(jwtTokenProvider.issueAccessToken(any(UserAccount.class), anyList(), anyList()))
                .thenReturn("signed-access-token");
        when(jwtTokenProvider.getAccessTokenTtlSeconds()).thenReturn(900L);
        when(permissionGroupService.effectivePermissions(any())).thenReturn(List.of());
        when(passwordBreachService.isBreached(anyString())).thenReturn(false);
    }

    @Test
    void selfRegistrationAsAdminIsRejected() {
        RegisterRequest request = new RegisterRequest(
                "Aarav Sharma", "aarav@example.com", "+919876543210", "StrongPassword!123", PublicRole.ADMIN);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_INVALID_ROLE_REQUEST");
                });

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void duplicateEmailRegistrationReturnsConflict() {
        when(userAccountRepository.existsByEmailIgnoreCase("aarav@example.com")).thenReturn(true);

        RegisterRequest request = new RegisterRequest(
                "Aarav Sharma", "aarav@example.com", null, "StrongPassword!123", PublicRole.BUYER);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_DUPLICATE_EMAIL_OR_PHONE");
                });
    }

    @Test
    void successfulRegistrationCreatesPendingBuyerOtpAndOutboxEvent() {
        Role buyerRole = role(PublicRole.BUYER);
        when(roleRepository.findByCode(PublicRole.BUYER)).thenReturn(Optional.of(buyerRole));
        when(passwordEncoder.encode("StrongPassword!123")).thenReturn("bcrypt-hash");

        RegisterResponse response = authService.register(new RegisterRequest(
                "Aarav Sharma", " Aarav@Example.com ", "+919876543210", "StrongPassword!123", PublicRole.BUYER));

        assertThat(response.userId()).isNotNull();
        assertThat(response.accountStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
        assertThat(response.roles()).containsExactly("BUYER");

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("aarav@example.com");
        assertThat(userCaptor.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(userCaptor.getValue().getAccountStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);

        verify(userRoleRepository).save(any(UserRole.class));
        ArgumentCaptor<OtpChallenge> otpCaptor = ArgumentCaptor.forClass(OtpChallenge.class);
        verify(otpChallengeRepository).save(otpCaptor.capture());
        assertThat(otpCaptor.getValue().getTarget()).isEqualTo("+919876543210");
        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserAccountRegistered"),
                anyString(), anyMap());
    }

    @Test
    void loginWithUnknownIdentifierFails() {
        when(userAccountRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@example.com", "whatever", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getCode()).isEqualTo("AUTH_INVALID_CREDENTIALS");
                });
    }

    @Test
    void loginWithWrongPasswordIsAuditedAndRejected() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(user.getEmail(), "wrong-password", null)))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("AUTH_INVALID_CREDENTIALS"));

        ArgumentCaptor<IdentityAuditLog> auditCaptor = ArgumentCaptor.forClass(IdentityAuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo("LOGIN_FAILED");
        verify(refreshSessionRepository, never()).save(any(RefreshSession.class));
    }

    @Test
    void wrongPasswordIncrementsFailedLoginCount() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(user.getEmail(), "wrong-password", null)))
                .isInstanceOf(IdentityException.class);

        assertThat(user.getFailedLoginCount()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNull();
        verify(userAccountRepository).save(user);
    }

    @Test
    void fifthWrongPasswordLocksAccount() {
        UserAccount user = activeUser();
        user.setFailedLoginCount(4);
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(user.getEmail(), "wrong-password", null)))
                .isInstanceOf(IdentityException.class);

        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        verify(userAccountRepository).save(user);
    }

    @Test
    void lockedAccountIsRejectedWithLockedStatus() {
        UserAccount user = activeUser();
        user.setLockedUntil(Instant.now().plusSeconds(60));
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest(user.getEmail(), "StrongPassword!123", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(ex.getCode()).isEqualTo("AUTH_ACCOUNT_LOCKED");
                });
    }

    @Test
    void suspendedAccountCannotLogin() {
        UserAccount user = activeUser();
        user.setAccountStatus(AccountStatus.SUSPENDED);
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(
                new LoginRequest(user.getEmail(), "StrongPassword!123", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("AUTH_ACCOUNT_SUSPENDED");
                });
    }

    @Test
    void loginIssuesAccessAndRefreshTokens() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of());
        when(userPermissionRepository.findByUserIdWithPermission(user.getId())).thenReturn(List.of());

        AuthTokenResponse response = authService.login(
                new LoginRequest(user.getEmail(), "StrongPassword!123", "junit-agent"));

        assertThat(response.accessToken()).isEqualTo("signed-access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(900L);
        assertThat(response.user().userId()).isEqualTo(user.getId());

        ArgumentCaptor<RefreshSession> sessionCaptor = ArgumentCaptor.forClass(RefreshSession.class);
        verify(refreshSessionRepository).save(sessionCaptor.capture());
        assertThat(sessionCaptor.getValue().getTokenHash()).isNotEqualTo(response.refreshToken());
        assertThat(sessionCaptor.getValue().getDeviceInfo()).isEqualTo("junit-agent");
        assertThat(sessionCaptor.getValue().isRevoked()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void buyerLoginStripsStaffPermissionsFromToken() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);
        Role buyerRole = role(PublicRole.BUYER);
        UserRole assignment = new UserRole();
        assignment.setUserId(user.getId());
        assignment.setRoleId(buyerRole.getId());
        ReflectionTestUtils.setField(assignment, "role", buyerRole);
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of(assignment));
        when(permissionGroupService.effectivePermissions(user.getId()))
                .thenReturn(List.of("IDENTITY_STAFF_CREATE", "ORDER_READ"));

        authService.login(new LoginRequest(user.getEmail(), "StrongPassword!123", null));

        ArgumentCaptor<List<String>> permissionsCaptor = ArgumentCaptor.forClass(List.class);
        verify(jwtTokenProvider).issueAccessToken(eq(user), anyList(), permissionsCaptor.capture());
        assertThat(permissionsCaptor.getValue()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void loginMergesRoleDefaultsWithDirectGrantsWithoutDuplicates() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);

        Role adminRole = role(PublicRole.ADMIN);
        UserRole assignment = new UserRole();
        assignment.setUserId(user.getId());
        assignment.setRoleId(adminRole.getId());
        ReflectionTestUtils.setField(assignment, "role", adminRole);
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of(assignment));
        when(rolePermissionRepository.findPermissionCodesByRoleIds(List.of(adminRole.getId())))
                .thenReturn(List.of("IDENTITY_STAFF_CREATE"));

        UserPermission directGrant = new UserPermission();
        directGrant.setUserId(user.getId());
        directGrant.setPermissionId(UUID.randomUUID());
        ReflectionTestUtils.setField(directGrant, "permission", permission("IDENTITY_STAFF_CREATE"));
        when(userPermissionRepository.findByUserIdWithPermission(user.getId()))
                .thenReturn(List.of(directGrant));
        when(permissionGroupService.effectivePermissions(user.getId()))
                .thenReturn(List.of("IDENTITY_STAFF_CREATE"));

        authService.login(new LoginRequest(user.getEmail(), "StrongPassword!123", null));

        ArgumentCaptor<List<String>> rolesCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> permissionsCaptor = ArgumentCaptor.forClass(List.class);
        verify(jwtTokenProvider).issueAccessToken(eq(user), rolesCaptor.capture(), permissionsCaptor.capture());
        assertThat(rolesCaptor.getValue()).containsExactly("ADMIN");
        assertThat(permissionsCaptor.getValue()).containsExactly("IDENTITY_STAFF_CREATE");
    }

    @Test
    void replayedRefreshTokenRevokesWholeFamily() {
        UserAccount user = activeUser();
        String rawToken = "replayed-refresh-token";
        UUID familyId = UUID.randomUUID();
        RefreshSession session = refreshSession(user.getId(), familyId, rawToken);
        session.setRevoked(true);
        when(refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawToken, null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getCode()).isEqualTo("AUTH_REFRESH_TOKEN_REUSE_DETECTED");
                });

        verify(refreshSessionRepository).revokeFamily(eq(familyId), any(Instant.class));
        verify(refreshSessionRepository, never()).save(any(RefreshSession.class));
    }

    @Test
    void refreshRotatesTokenWithinSameFamily() {
        UserAccount user = activeUser();
        String rawToken = "valid-refresh-token";
        UUID familyId = UUID.randomUUID();
        RefreshSession session = refreshSession(user.getId(), familyId, rawToken);
        when(refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(session));
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of());
        when(userPermissionRepository.findByUserIdWithPermission(user.getId())).thenReturn(List.of());

        AuthTokenResponse response = authService.refresh(new RefreshTokenRequest(rawToken, "junit-agent"));

        assertThat(response.refreshToken()).isNotBlank().isNotEqualTo(rawToken);
        assertThat(session.isRevoked()).isTrue();
        assertThat(session.getRevokedAt()).isNotNull();

        ArgumentCaptor<RefreshSession> sessionCaptor = ArgumentCaptor.forClass(RefreshSession.class);
        verify(refreshSessionRepository, times(2)).save(sessionCaptor.capture());
        RefreshSession rotated = sessionCaptor.getAllValues().get(1);
        assertThat(rotated.getFamilyId()).isEqualTo(familyId);
    }

    @Test
    void logoutCanRevokeEverySessionOfTheUser() {
        UUID userId = UUID.randomUUID();

        authService.logout(userId, null, null, new LogoutRequest(null, true));

        verify(refreshSessionRepository).revokeAllForUser(eq(userId), any(Instant.class));
        ArgumentCaptor<IdentityAuditLog> auditCaptor = ArgumentCaptor.forClass(IdentityAuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo("LOGOUT_ALL_SESSIONS");
    }

    @Test
    void expiredRefreshTokenIsRejectedAndRevoked() {
        UserAccount user = activeUser();
        String rawToken = "expired-refresh-token";
        RefreshSession session = refreshSession(user.getId(), UUID.randomUUID(), rawToken);
        session.setExpiresAt(Instant.now().minusSeconds(30));
        when(refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(session));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawToken, null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getCode()).isEqualTo("AUTH_INVALID_REFRESH_TOKEN");
                });

        assertThat(session.isRevoked()).isTrue();
        verify(refreshSessionRepository).save(session);
    }

    @Test
    void otpVerificationActivatesPendingAccountAndIssuesTokens() {
        UserAccount user = activeUser();
        user.setAccountStatus(AccountStatus.PENDING_VERIFICATION);

        OtpChallenge challenge = new OtpChallenge();
        challenge.setTarget(user.getEmail());
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("otp-hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        user.getEmail(), OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of());
        when(userPermissionRepository.findByUserIdWithPermission(user.getId())).thenReturn(List.of());

        AuthTokenResponse response = authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                user.getEmail(), OtpPurpose.LOGIN, "123456", "junit-agent"));

        assertThat(challenge.isVerified()).isTrue();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.accessToken()).isEqualTo("signed-access-token");
        assertThat(response.refreshToken()).isNotBlank();
        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserAccountStatusChanged"),
                eq(user.getId().toString()), anyMap());
    }

    @Test
    void otpVerificationRejectsPasswordResetPurpose() {
        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "aarav@example.com", OtpPurpose.PASSWORD_RESET, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED");
                });

        verify(otpChallengeRepository, never())
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(anyString(), any());
        verify(jwtTokenProvider, never()).issueAccessToken(any(UserAccount.class), anyList(), anyList());
        verify(refreshSessionRepository, never()).save(any(RefreshSession.class));
    }

    @Test
    void otpVerificationIssuesTokensForRegistrationPurpose() {
        UserAccount user = activeUser();
        user.setAccountStatus(AccountStatus.PENDING_VERIFICATION);
        OtpChallenge challenge = new OtpChallenge();
        challenge.setTarget(user.getEmail());
        challenge.setPurpose(OtpPurpose.REGISTRATION);
        challenge.setOtpHash("otp-hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        when(otpChallengeRepository
                .findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                        user.getEmail(), OtpPurpose.REGISTRATION))
                .thenReturn(Optional.of(challenge));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(userAccountRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(userRoleRepository.findByUserIdWithRole(user.getId())).thenReturn(List.of());
        when(userPermissionRepository.findByUserIdWithPermission(user.getId())).thenReturn(List.of());

        AuthTokenResponse response = authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                user.getEmail(), OtpPurpose.REGISTRATION, "123456", null));

        assertThat(challenge.isVerified()).isTrue();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.accessToken()).isEqualTo("signed-access-token");
    }

    @Test
    void expiredOtpChallengeIsRejected() {
        OtpChallenge expired = new OtpChallenge();
        expired.setTarget("aarav@example.com");
        expired.setOtpHash("hash");
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
                "aarav@example.com", com.revocart.identity.entity.OtpPurpose.LOGIN))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "aarav@example.com", com.revocart.identity.entity.OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    private UserAccount activeUser() {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        user.setFullName("Aarav Sharma");
        user.setEmail("aarav@example.com");
        user.setPhone("+919876543210");
        user.setPasswordHash("stored-hash");
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setInternalStaff(false);
        return user;
    }

    private RefreshSession refreshSession(UUID userId, UUID familyId, String rawToken) {
        RefreshSession session = new RefreshSession();
        session.setUserId(userId);
        session.setFamilyId(familyId);
        session.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        session.setRevoked(false);
        session.setExpiresAt(Instant.now().plusSeconds(3600));
        return session;
    }

    @Test
    void mobileLoginResolvesSameAccount() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);
        when(jwtTokenProvider.issueAccessToken(any(UserAccount.class), anyList(), anyList()))
                .thenReturn("signed-access-token");

        AuthTokenResponse response = authService.login(new LoginRequest("9876543210", "StrongPassword!123", null));

        assertThat(response.accessToken()).isEqualTo("signed-access-token");
    }

    @Test
    void mobileLoginNormalizesNumber() {
        UserAccount user = activeUser();
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPassword!123", "stored-hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("9876543210", "wrong-password", null)))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void otpVerificationWithExpiredChallengeFails() {
        UserAccount user = activeUser();
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919876543210");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("hash");
        challenge.setExpiresAt(Instant.now().minusSeconds(10));
        challenge.setAttempts(0);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    @Test
    void otpVerificationExceedsAttemptLimit() {
        UserAccount user = activeUser();
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919876543210");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        challenge.setAttempts(5);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    @Test
    void otpVerificationSuccessIssuesTokens() {
        UserAccount user = activeUser();
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919876543210");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("stored-hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        challenge.setAttempts(0);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("123456", "stored-hash")).thenReturn(true);
        when(jwtTokenProvider.issueAccessToken(any(UserAccount.class), anyList(), anyList()))
                .thenReturn("signed-access-token");

        AuthTokenResponse response = authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null));

        assertThat(response.accessToken()).isEqualTo("signed-access-token");
        assertThat(challenge.isVerified()).isTrue();
    }

    @Test
    void otpVerificationInvalidCodeIncrementsAttempts() {
        UserAccount user = activeUser();
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919876543210");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("stored-hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        challenge.setAttempts(0);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("123456", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
        assertThat(challenge.getAttempts()).isEqualTo(1);
    }

    @Test
    void otpVerificationUnknownMobileFails() {
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919999999999");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        challenge.setAttempts(0);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919999999999", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge));
        when(userAccountRepository.findByPhone("+919999999999")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919999999999", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    @Test
    void otpResendCooldownRejectsTooSoon() {
        UserAccount user = activeUser();
        OtpChallenge recent = new OtpChallenge();
        recent.setId(UUID.randomUUID());
        recent.setTarget("+919876543210");
        recent.setPurpose(OtpPurpose.LOGIN);
        org.springframework.test.util.ReflectionTestUtils.setField(recent, "createdAt", Instant.now());
        recent.setVerified(false);
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> authService.requestOtp(new com.revocart.identity.dto.request.OtpRequest(
                "+919876543210", com.revocart.identity.entity.OtpChannel.SMS, OtpPurpose.LOGIN)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(ex.getCode()).isEqualTo("AUTH_OTP_RESEND_COOLDOWN");
                });
    }

    @Test
    void verifiedOtpCannotBeReused() {
        UserAccount user = activeUser();
        OtpChallenge challenge = new OtpChallenge();
        challenge.setId(UUID.randomUUID());
        challenge.setTarget("+919876543210");
        challenge.setPurpose(OtpPurpose.LOGIN);
        challenge.setOtpHash("stored-hash");
        challenge.setExpiresAt(Instant.now().plusSeconds(300));
        challenge.setAttempts(0);
        challenge.setVerified(false);
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.of(challenge))
                .thenReturn(Optional.empty());
        when(userAccountRepository.findByPhone("+919876543210")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("123456", "stored-hash")).thenReturn(true);
        when(jwtTokenProvider.issueAccessToken(any(UserAccount.class), anyList(), anyList()))
                .thenReturn("signed-access-token");

        authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null));

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    @Test
    void otpReplayIsRejected() {
        when(otpChallengeRepository.findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc("+919876543210", OtpPurpose.LOGIN))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.verifyOtp(new com.revocart.identity.dto.request.OtpVerifyRequest(
                "+919876543210", OtpPurpose.LOGIN, "123456", null)))
                .isInstanceOfSatisfying(IdentityException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo("AUTH_OTP_INVALID_OR_EXPIRED"));
    }

    private Permission permission(String code) {
        Permission permission = new Permission();
        permission.setId(UUID.randomUUID());
        permission.setCode(code);
        permission.setModuleScope("M01");
        return permission;
    }

    private Role role(PublicRole code) {
        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setCode(code);
        return role;
    }
}
