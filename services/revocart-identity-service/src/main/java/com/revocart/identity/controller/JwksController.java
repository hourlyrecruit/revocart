package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.security.JwtTokenProvider;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "07 - Jwks", description = "Manages JSON Web Key Set publication.")
@RestController
public class JwksController {

    private final JwtTokenProvider jwtTokenProvider;

    public JwksController(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "JWK set returned.", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = Map.class)))
    })
    @Operation(summary = "Get jwk set",
            description = """
                    PURPOSE:
                    Returns the public JSON Web Key Set used to verify identity service JWTs.

                    WHAT THIS API DOES:
                    Publishes the current RSA public keys in JWK format.

                    WHEN TO USE:
                    Use from gateways or services that need to validate JWT signatures.

                    IMPORTANT BUSINESS RULES:
                    - Returns public keys only.
                    - No authentication is required.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping(value = "/api/v1/auth/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> getJwkSet() {
        return jwtTokenProvider.getJwkSetJson();
    }
}