package com.revocart.supportnotification.service;

import com.revocart.supportnotification.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Notification facade. Delivery attempts, templates, preferences, retries and escalation
 * are handled by {@link NotificationDeliveryService}. There is deliberately no buyer inbox.
 */
@Service
public class NotificationService {

    private static final Set<String> CHANNELS = Set.of("EMAIL", "SMS", "IN_APP");

    private final JdbcTemplate jdbc;
    private final NotificationDeliveryService deliveryService;

    public NotificationService(JdbcTemplate jdbc, NotificationDeliveryService deliveryService) {
        this.jdbc = jdbc;
        this.deliveryService = deliveryService;
    }

    @Transactional
    public NotificationResponse createInternal(CreateNotificationRequest request) {
        if (request.userId() == null || request.type() == null || request.type().isBlank()
                || request.title() == null || request.title().isBlank()
                || request.message() == null || request.message().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "User, type, title and message are required.");
        }
        String category = request.type().trim().toUpperCase(Locale.ROOT);
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("title", request.title().trim());
        variables.put("message", request.message().trim());
        variables.put("type", category);
        if (request.relatedEntityType() != null) {
            variables.put("relatedEntityType", request.relatedEntityType());
        }
        if (request.relatedEntityId() != null) {
            variables.put("relatedEntityId", request.relatedEntityId().toString());
        }
        UUID batchId = UUID.randomUUID();
        deliveryService.dispatch(new NotificationDeliveryService.DispatchRequest(
                category, request.type().trim(), false, request.userId(), null, "BUYER",
                category + "_" + batchId, request.title().trim(), request.message().trim(),
                variables, request.relatedEntityType(), request.relatedEntityId(), null, null));
        return new NotificationResponse(batchId, request.userId(), request.type().trim(),
                request.title().trim(), request.message().trim(), request.relatedEntityType(),
                request.relatedEntityId(), true, Instant.now(), null);
    }

    @Transactional
    public NotificationResponse createInternalExtended(CreateNotificationRequest request, String category,
                                                      boolean critical, Map<String, Object> variables,
                                                      String recipientEmail, String recipientMobile,
                                                      String dedupeKey) {
        if (request.userId() == null || request.title() == null || request.title().isBlank()
                || request.message() == null || request.message().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "User, title and message are required.");
        }
        String eventCategory = category == null || category.isBlank()
                ? request.type().trim().toUpperCase(Locale.ROOT) : category.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> vars = new LinkedHashMap<>();
        if (variables != null) {
            vars.putAll(variables);
        }
        vars.put("title", request.title().trim());
        vars.put("message", request.message().trim());
        if (recipientEmail != null) {
            vars.put("recipientEmail", recipientEmail);
        }
        if (recipientMobile != null) {
            vars.put("recipientMobile", recipientMobile);
        }
        UUID batchId = UUID.randomUUID();
        deliveryService.dispatch(new NotificationDeliveryService.DispatchRequest(
                eventCategory, request.type().trim(), critical, request.userId(), null, "BUYER",
                dedupeKey == null ? eventCategory + "_" + batchId : dedupeKey,
                request.title().trim(), request.message().trim(), vars,
                request.relatedEntityType(), request.relatedEntityId(), recipientEmail, recipientMobile));
        return new NotificationResponse(batchId, request.userId(), request.type().trim(),
                request.title().trim(), request.message().trim(), request.relatedEntityType(),
                request.relatedEntityId(), true, Instant.now(), null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Long.class);
        Long sent = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification_deliveries WHERE status = 'SENT'", Long.class);
        Long failed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification_deliveries WHERE status = 'FAILED'", Long.class);
        Long escalated = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification_deliveries WHERE status = 'ESCALATED'", Long.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalDeliveries", total == null ? 0 : total);
        result.put("sentDeliveries", sent == null ? 0 : sent);
        result.put("failedDeliveries", failed == null ? 0 : failed);
        result.put("escalatedDeliveries", escalated == null ? 0 : escalated);
        return result;
    }

    public void notifyBuyer(UUID userId, String category, String type, String title, String message,
                            String relatedEntityType, UUID relatedEntityId, boolean critical,
                            String recipientEmail, String recipientMobile, String dedupeKey) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("title", title);
        vars.put("message", message);
        if (relatedEntityType != null) {
            vars.put("relatedEntityType", relatedEntityType);
        }
        if (relatedEntityId != null) {
            vars.put("relatedEntityId", relatedEntityId.toString());
        }
        UUID batchId = UUID.randomUUID();
        deliveryService.dispatch(new NotificationDeliveryService.DispatchRequest(
                category, type, critical, userId, null, "BUYER",
                dedupeKey == null ? category + "_" + batchId : dedupeKey,
                title, message, vars, relatedEntityType, relatedEntityId, recipientEmail, recipientMobile));
    }

    public record CreateNotificationRequest(UUID userId, String type, String title, String message,
                                            String relatedEntityType, UUID relatedEntityId) {
    }

    public record NotificationResponse(UUID id, UUID userId, String type, String title, String message,
                                       String relatedEntityType, UUID relatedEntityId, boolean accepted,
                                       Instant createdAt, Instant readAt) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
