package com.revocart.supportnotification.controller;

import com.revocart.supportnotification.exception.ApiException;
import com.revocart.supportnotification.service.NotificationService;
import com.revocart.supportnotification.service.SupportService;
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

    @PostMapping("/notifications")
    public ResponseEntity<com.revocart.supportnotification.dto.response.NotificationResponse> createNotification(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody com.revocart.supportnotification.dto.request.CreateNotificationRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(notificationService.createInternal(request));
    }

    @GetMapping("/support/stats")
    public ResponseEntity<Map<String, Object>> supportStats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(supportService.stats());
    }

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
