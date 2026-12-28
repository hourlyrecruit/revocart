package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.LoginRequest;
import com.revocart.identity.dto.request.LogoutRequest;
import com.revocart.identity.dto.request.OtpRequest;
import com.revocart.identity.dto.request.OtpVerifyRequest;
import com.revocart.identity.dto.request.RefreshTokenRequest;
import com.revocart.identity.dto.request.RegisterRequest;
import com.revocart.identity.dto.response.AuthTokenResponse;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.dto.response.RegisterResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.AuthService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "05 - Auth", description = "Manages registration, OTP, login, refresh, and logout operations.")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Account created in PENDING_VERIFICATION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RegisterResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, IDENTITY_WEAK_PASSWORD or IDENTITY_BREACHED_PASSWORD.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "IDENTITY_INVALID_ROLE_REQUEST (ADMIN cannot self-register).", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_DUPLICATE_EMAIL_OR_PHONE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Register",
            description = """
                    PURPOSE:
                    Creates a new user account in PENDING_VERIFICATION status.

                    WHAT THIS API DOES:
                    Validates the registration request, checks for duplicate email or phone, and creates the account.

                    WHEN TO USE:
                    Use when a new buyer or user needs to create an account.

                    IMPORTANT BUSINESS RULES:
                    - ADMIN cannot self-register through this endpoint.
                    - Duplicate email or phone values are rejected.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP challenge created; delivery is best effort.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OtpRequestResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_SUSPENDED or AUTH_ACCOUNT_DEACTIVATED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "RATE_LIMIT_EXCEEDED; see the Retry-After header.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Request otp",
            description = """
                    PURPOSE:
                    Creates an OTP challenge for login or verification.

                    WHAT THIS API DOES:
                    Validates the request, creates an OTP challenge, and sends it through the configured channel.

                    WHEN TO USE:
                    Use when an OTP is needed for authentication or verification.

                    IMPORTANT BUSINESS RULES:
                    - Delivery is best effort.
                    - Rate limiting may apply.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/otp/request")
    public ResponseEntity<OtpRequestResponse> requestOtp(@Valid @RequestBody OtpRequest request) {
        return ResponseEntity.ok(authService.requestOtp(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP accepted; tokens issued and the account is activated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthTokenResponse.class))),
            @ApiResponse(responseCode = "400", description = "AUTH_OTP_INVALID_OR_EXPIRED or VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_SUSPENDED or AUTH_ACCOUNT_DEACTIVATED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "RATE_LIMIT_EXCEEDED; see the Retry-After header.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Verify otp",
            description = """
                    PURPOSE:
                    Verifies an OTP and issues authentication tokens.

                    WHAT THIS API DOES:
                    Validates the OTP challenge, activates the account when needed, and returns access and refresh tokens.

                    WHEN TO USE:
                    Use after receiving an OTP.

                    IMPORTANT BUSINESS RULES:
                    - Suspended or deactivated accounts cannot verify.
                    - Rate limiting may apply.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/otp/verify")
    public ResponseEntity<AuthTokenResponse> verifyOtp(@Valid @RequestBody OtpVerifyRequest request) {
        return ResponseEntity.ok(authService.verifyOtp(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credentials accepted; tokens issued.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthTokenResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "AUTH_INVALID_CREDENTIALS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "AUTH_ACCOUNT_SUSPENDED, AUTH_ACCOUNT_DEACTIVATED or AUTH_ACCOUNT_NOT_VERIFIED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "423", description = "AUTH_ACCOUNT_LOCKED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "RATE_LIMIT_EXCEEDED; see the Retry-After header.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Login",
            description = """
                    PURPOSE:
                    Authenticates a user with email or phone and password.

                    WHAT THIS API DOES:
                    Validates credentials, checks account status, and issues access and refresh tokens.

                    WHEN TO USE:
                    Use when a user logs in with a password.

                    IMPORTANT BUSINESS RULES:
                    - Pending verification accounts cannot log in.
                    - Suspended or deactivated accounts are rejected.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refresh token rotated; new tokens issued.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthTokenResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "AUTH_INVALID_REFRESH_TOKEN or AUTH_REFRESH_TOKEN_REUSE_DETECTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Refresh",
            description = """
                    PURPOSE:
                    Rotates a refresh token and issues new tokens.

                    WHAT THIS API DOES:
                    Validates the refresh token, rotates it, and returns new access and refresh tokens.

                    WHEN TO USE:
                    Use when an access token has expired.

                    IMPORTANT BUSINESS RULES:
                    - Reuse of a revoked refresh token is detected and rejected.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/token/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Session revoked (one session or all sessions)."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED; a valid access token is required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Logout",
            description = """
                    PURPOSE:
                    Revokes the current session or all sessions for the authenticated user.

                    WHAT THIS API DOES:
                    Revokes the access token JTI and, when requested, all refresh sessions.

                    WHEN TO USE:
                    Use when a user logs out.

                    IMPORTANT BUSINESS RULES:
                    - Logout is idempotent.
                    - Token revocation is recorded.

                    AUTHORIZATION:
                    Requires a valid bearer access token.
                    """)
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt,
                                       @RequestBody(required = false) LogoutRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        String jti = jwt.getId();
        authService.logout(userId, jti, jwt.getExpiresAt(), request);
        return ResponseEntity.noContent().build();
    }
}