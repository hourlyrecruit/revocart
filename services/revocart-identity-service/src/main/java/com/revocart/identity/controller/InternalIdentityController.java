package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.service.AdminCustomerService;
import com.revocart.identity.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@Tag(name = "06 - Internal Identity", description = "Manages internal identity statistics endpoints.")
@RestController
@RequestMapping("/internal/v1/identity")
public class InternalIdentityController {

    private final AdminCustomerService adminCustomerService;
    private final String internalToken;

    public InternalIdentityController(AdminCustomerService adminCustomerService,
                                      @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.adminCustomerService = adminCustomerService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Identity statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "Internal service token is invalid.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get identity statistics",
            description = """
                    PURPOSE:
                    Returns aggregate identity statistics for internal service callers.

                    WHAT THIS API DOES:
                    Counts total users, buyers, admins, and active accounts.

                    WHEN TO USE:
                    Use from internal services that need identity metrics.

                    IMPORTANT BUSINESS RULES:
                    - Requires the configured internal service token.
                    - Not intended for public browser clients.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String providedToken) {
        verifyInternalToken(providedToken);
        return ResponseEntity.ok(adminCustomerService.stats());
    }

    private void verifyInternalToken(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Internal service token is invalid.");
        }
    }
}