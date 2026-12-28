package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.UpdateProfileRequest;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.UserProfileService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "08 - User", description = "Manages the authenticated user's profile.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserProfileService userProfileService;

    public UserController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile of the authenticated caller.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get current user",
            description = """
                    PURPOSE:
                    Returns the profile of the authenticated user.

                    WHAT THIS API DOES:
                    Reads the caller's identity and returns the stored profile.

                    WHEN TO USE:
                    Use to display or refresh the current user's profile.

                    IMPORTANT BUSINESS RULES:
                    - The caller must be authenticated.
                    - The user record must exist.

                    AUTHORIZATION:
                    Requires a valid bearer access token.
                    """)
    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(userProfileService.getProfile(UUID.fromString(jwt.getSubject())));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated profile returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_DUPLICATE_EMAIL_OR_PHONE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update current user",
            description = """
                    PURPOSE:
                    Updates the authenticated user's profile.

                    WHAT THIS API DOES:
                    Validates the request and updates the stored profile fields.

                    WHEN TO USE:
                    Use when a user edits their own profile.

                    IMPORTANT BUSINESS RULES:
                    - The caller can update only their own profile.
                    - Validation rules are enforced.

                    AUTHORIZATION:
                    Requires a valid bearer access token.
                    """)
    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateCurrentUser(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userProfileService.updateProfile(UUID.fromString(jwt.getSubject()), request));
    }
}