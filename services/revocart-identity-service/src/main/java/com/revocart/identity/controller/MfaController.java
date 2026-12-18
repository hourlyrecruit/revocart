package com.revocart.identity.controller;

import com.revocart.identity.dto.request.MfaDisableRequest;
import com.revocart.identity.dto.request.MfaVerifyRequest;
import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.request.RecoveryCodeUseRequest;
import com.revocart.identity.dto.response.MfaSetupResponse;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.MfaManagementService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class MfaController {

    private final MfaManagementService mfaManagementService;

    public MfaController(MfaManagementService mfaManagementService) {
        this.mfaManagementService = mfaManagementService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "MFA setup initiated; scan the provisioning URI."),
            @ApiResponse(responseCode = "409", description = "MFA already enabled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/users/me/mfa/setup")
    public ResponseEntity<MfaSetupResponse> setupMfa(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(mfaManagementService.setupMfa(userId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "MFA verified and enabled."),
            @ApiResponse(responseCode = "400", description = "Invalid MFA code.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/users/me/mfa/verify")
    public ResponseEntity<Void> verifyMfa(@AuthenticationPrincipal Jwt jwt,
                                          @Valid @RequestBody MfaVerifyRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        mfaManagementService.verifyMfa(userId, request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "MFA disabled."),
            @ApiResponse(responseCode = "400", description = "MFA not enabled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid password.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/users/me/mfa/disable")
    public ResponseEntity<Void> disableMfa(@AuthenticationPrincipal Jwt jwt,
                                           @Valid @RequestBody MfaDisableRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        mfaManagementService.disableMfa(userId, request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recovery code used."),
            @ApiResponse(responseCode = "400", description = "Invalid recovery code.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/users/me/mfa/recovery")
    public ResponseEntity<Void> useRecoveryCode(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody RecoveryCodeUseRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        mfaManagementService.useRecoveryCode(userId, request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset OTP sent (if email exists). Local development may return the code.")
    })
    @PostMapping("/auth/password-reset/request")
    public ResponseEntity<OtpRequestResponse> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        return ResponseEntity.ok(mfaManagementService.requestPasswordReset(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password reset completed."),
            @ApiResponse(responseCode = "400", description = "Invalid OTP or weak password.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/auth/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        mfaManagementService.confirmPasswordReset(request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account unlocked."),
            @ApiResponse(responseCode = "404", description = "User not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_USER_STATUS')")
    @PostMapping("/admin/users/{userId}/unlock")
    public ResponseEntity<Void> adminUnlock(@PathVariable UUID userId) {
        // Admin user ID would come from JWT in production; using a placeholder
        mfaManagementService.adminUnlock(userId);
        return ResponseEntity.noContent().build();
    }
}