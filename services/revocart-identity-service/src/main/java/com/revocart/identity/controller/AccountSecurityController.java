package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.AccountSecurityService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Account security endpoints for password reset and administrative account unlock.
 */
@Tag(name = "01 - Account Security", description = "Manages password reset and account security operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class AccountSecurityController {

    private final AccountSecurityService accountSecurityService;

    public AccountSecurityController(AccountSecurityService accountSecurityService) {
        this.accountSecurityService = accountSecurityService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset OTP sent. The response may include a development-only code.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OtpRequestResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Request password reset",
            description = """
                    PURPOSE:
                    Starts a password reset flow by sending an OTP to the supplied email address.

                    WHAT THIS API DOES:
                    Looks up the account, creates a password reset OTP challenge, and sends the code through the notification service.

                    WHEN TO USE:
                    Use when a user has forgotten a password and needs a reset code.

                    IMPORTANT BUSINESS RULES:
                    - The response does not reveal whether the email exists.
                    - Suspended or deactivated accounts do not receive a reset code.
                    - A development-only code may be returned when OTP exposure is enabled.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/auth/password-reset/request")
    public ResponseEntity<OtpRequestResponse> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        return ResponseEntity.ok(accountSecurityService.requestPasswordReset(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password reset completed."),
            @ApiResponse(responseCode = "400", description = "AUTH_OTP_INVALID_OR_EXPIRED, USER_NOT_FOUND, IDENTITY_PASSWORD_REUSED, IDENTITY_WEAK_PASSWORD or IDENTITY_BREACHED_PASSWORD.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Confirm password reset",
            description = """
                    PURPOSE:
                    Completes a password reset using a valid OTP and a new password.

                    WHAT THIS API DOES:
                    Validates the OTP challenge, checks the password policy and history, stores the new password, and revokes existing sessions.

                    WHEN TO USE:
                    Use after receiving the password reset OTP.

                    IMPORTANT BUSINESS RULES:
                    - The new password must satisfy the configured policy.
                    - Reused recent passwords are rejected.
                    - Existing refresh sessions are revoked.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @PostMapping("/auth/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        accountSecurityService.confirmPasswordReset(request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account unlocked."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs IDENTITY_USER_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasAuthority('IDENTITY_USER_STATUS')")
    @Operation(summary = "Admin unlock",
            description = """
                    PURPOSE:
                    Clears failed-login counters and any lockout on a user account.

                    WHAT THIS API DOES:
                    Resets the failed login count and locked-until timestamp for the selected user.

                    WHEN TO USE:
                    Use when an authorized administrator needs to unlock a locked account.

                    IMPORTANT BUSINESS RULES:
                    - Does not change account status.
                    - The target user must exist.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_USER_STATUS in the identity service.
                    """)
    @PostMapping("/admin/users/{userId}/unlock")
    public ResponseEntity<Void> adminUnlock(@PathVariable UUID userId) {
        accountSecurityService.adminUnlock(userId);
        return ResponseEntity.noContent().build();
    }
}