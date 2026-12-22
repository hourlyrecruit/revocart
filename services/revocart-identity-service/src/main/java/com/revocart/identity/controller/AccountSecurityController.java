package com.revocart.identity.controller;
import io.swagger.v3.oas.annotations.Operation;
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

@Tag(name = "01 - Account Security", description = "Manages Account Security operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class AccountSecurityController {

    private final AccountSecurityService accountSecurityService;

    public AccountSecurityController(AccountSecurityService accountSecurityService) {
        this.accountSecurityService = accountSecurityService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset OTP sent (if email exists). Local development may return the code.")
    })
    @Operation(summary = "Request password reset")
    @PostMapping("/auth/password-reset/request")
    public ResponseEntity<OtpRequestResponse> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        return ResponseEntity.ok(accountSecurityService.requestPasswordReset(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password reset completed."),
            @ApiResponse(responseCode = "400", description = "Invalid OTP or weak password.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Confirm password reset")
    @PostMapping("/auth/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        accountSecurityService.confirmPasswordReset(request);
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account unlocked."),
            @ApiResponse(responseCode = "404", description = "User not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_USER_STATUS')")
    @Operation(summary = "Admin unlock")
    @PostMapping("/admin/users/{userId}/unlock")
    public ResponseEntity<Void> adminUnlock(@PathVariable UUID userId) {
        accountSecurityService.adminUnlock(userId);
        return ResponseEntity.noContent().build();
    }
}
