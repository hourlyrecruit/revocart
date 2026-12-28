package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.exception.ApiException;
import com.revocart.supportnotification.exception.ErrorResponse;
import com.revocart.supportnotification.service.NotificationService;
import com.revocart.supportnotification.service.SupportService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@Tag(name = "02 - Internal Support", description = "Manages Internal Support operations for this service.")
@RestController
@RequestMapping("/internal/v1")
public class InternalSupportController {

    private final NotificationService notificationService;
    private final SupportService supportService;
    private final String internalToken;

    public InternalSupportController(NotificationService notificationService,
                                     SupportService supportService,
                                     @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.notificationService = notificationService;
        this.supportService = supportService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Notification created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.NotificationResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create notification", description = "PURPOSE: Creates a notification for another service. WHAT: Validates and stores the notification. WHEN: When an internal service needs to notify a user. AUTHORIZATION: Internal service; requires the X-Internal-Token header.")
    @PostMapping("/notifications")
    public ResponseEntity<com.revocart.supportnotification.dto.response.NotificationResponse> createNotification(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody com.revocart.supportnotification.dto.request.CreateNotificationRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(notificationService.createInternal(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support stats returned."),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Support stats", description = "PURPOSE: Returns support statistics to internal services. WHAT: Returns ticket counts and totals. WHEN: When an internal service needs support stats. AUTHORIZATION: Internal service; requires the X-Internal-Token header.")
    @GetMapping("/support/stats")
    public ResponseEntity<Map<String, Object>> supportStats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(supportService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification stats returned."),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Notification stats", description = "PURPOSE: Returns notification statistics to internal services. WHAT: Returns delivery counts and totals. WHEN: When an internal service needs notification stats. AUTHORIZATION: Internal service; requires the X-Internal-Token header.")
    @GetMapping("/notifications/stats")
    public ResponseEntity<Map<String, Object>> notificationStats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(notificationService.stats());
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
