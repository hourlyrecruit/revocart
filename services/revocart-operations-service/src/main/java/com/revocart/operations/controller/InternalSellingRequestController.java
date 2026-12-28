package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.response.AdminDetail;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.SellingRequestService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

@Tag(name = "08 - Internal Selling Request", description = "Manages internal selling request lookups.")
@RestController
@RequestMapping("/internal/v1/selling-requests")
public class InternalSellingRequestController {

    private final SellingRequestService sellingRequestService;
    private final String internalToken;

    public InternalSellingRequestController(SellingRequestService sellingRequestService,
                                            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.sellingRequestService = sellingRequestService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling request statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get selling request stats",
            description = """
                    PURPOSE:
                    Returns aggregate selling request statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts selling requests for reporting.

                    WHEN TO USE:
                    Use from internal services that need selling request metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(sellingRequestService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling request returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get selling request",
            description = """
                    PURPOSE:
                    Returns one selling request by ID for internal callers.

                    WHAT THIS API DOES:
                    Loads the selling request details.

                    WHEN TO USE:
                    Use from internal services that need selling request data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<AdminDetail> get(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(sellingRequestService.getInternal(id));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}