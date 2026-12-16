package com.revocart.supportnotification.service;

import com.revocart.supportnotification.config.NotificationProperties;
import com.revocart.supportnotification.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class NotificationDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");
    private static final Set<String> CHANNELS = Set.of("EMAIL", "SMS", "IN_APP");
    private static final Set<String> DELIVERY_STATUSES = Set.of("PENDING", "RETRY_SCHEDULED", "SENT", "FAILED", "ESCALATED");

    private final JdbcTemplate jdbc;
    private final NotificationProperties properties;
    private final RestClient gatewayClient;

    public NotificationDeliveryService(JdbcTemplate jdbc, NotificationProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        this.gatewayClient = RestClient.builder().requestFactory(factory).build();
    }

    public List<DeliveryResponse> dispatch(DispatchRequest request) {
        if (request == null || request.eventCategory() == null || request.eventCategory().isBlank()
                || request.title() == null || request.title().isBlank()
                || request.message() == null || request.message().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Event category, title and message are required.");
        }
        String category = request.eventCategory().trim().toUpperCase(Locale.ROOT);
        String dedupeKey = request.dedupeKey() == null || request.dedupeKey().isBlank()
                ? null : request.dedupeKey().trim();
        if (dedupeKey != null) {
            List<UUID> existingIds = jdbc.query(
                    "SELECT id FROM notification_deliveries WHERE dedupe_key LIKE ? ORDER BY created_at ASC",
                    (rs, n) -> rs.getObject("id", UUID.class),
                    dedupeKey + ":%");
            if (!existingIds.isEmpty()) {
                return existingIds.stream().map(this::getById).toList();
            }
        }
        Map<String, Object> vars = new LinkedHashMap<>();
        if (request.variables() != null) {
            vars.putAll(request.variables());
        }
        vars.putIfAbsent("title", request.title());
        vars.putIfAbsent("message", request.message());
        List<DeliveryResponse> result = new ArrayList<>();
        for (String channel : List.of("IN_APP", "EMAIL", "SMS")) {
            if (!isEnabled(request, category, channel)) {
                continue;
            }
            String subject = render(request.title(), vars);
            String body = render(request.message(), vars);
            TemplateRow template = findTemplate(category, channel);
            String templateKey = null;
            if (template != null) {
                templateKey = template.templateKey();
                if (template.subjectTemplate() != null && !template.subjectTemplate().isBlank()) {
                    subject = render(template.subjectTemplate(), vars);
                }
                body = render(template.bodyTemplate(), vars);
            }
            String recipient = resolveRecipient(request, channel, vars);
            String deliveryDedupe = dedupeKey == null ? null : dedupeKey + ":" + channel;
            UUID id = UUID.randomUUID();
            int maxRetries = Math.max(0, properties.getMaxRetries());
            long interval = Math.max(0, properties.getRetryIntervalSeconds());
            jdbc.update("""
                    INSERT INTO notification_deliveries (id, delivery_reference, template_key, event_category,
                        notification_type, critical, user_id, recipient_address, channel, subject, body, status,
                        attempt_count, max_retries, retry_interval_seconds, dedupe_key, related_entity_type,
                        related_entity_id, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?, ?, ?, ?, NOW(), NOW())
                    """, id, reference("RC-NTF"), templateKey, category, request.notificationType(), request.critical(),
                    request.userId(), recipient, channel, subject, body, maxRetries, interval, deliveryDedupe,
                    request.relatedEntityType(), request.relatedEntityId());
            result.add(attempt(id));
        }
        return result;
    }

    public void dispatchAdminOperational(String eventCategory, String notificationType, String title, String message,
                                         String relatedEntityType, UUID relatedEntityId, String dedupeKey) {
        String category = eventCategory == null ? "ADMIN_OPERATIONAL"
                : eventCategory.trim().toUpperCase(Locale.ROOT);
        List<AdminRecipient> recipients = jdbc.query("""
                SELECT admin_id, email, mobile FROM notification_admin_recipients
                WHERE event_category = ? AND active = TRUE
                """, (rs, n) -> new AdminRecipient(rs.getObject("admin_id", UUID.class),
                rs.getString("email"), rs.getString("mobile")), category);
        for (AdminRecipient recipient : recipients) {
            Map<String, Object> vars = new LinkedHashMap<>();
            vars.put("title", title);
            vars.put("message", message);
            if (relatedEntityId != null) {
                vars.put("relatedEntityId", relatedEntityId.toString());
            }
            dispatch(new DispatchRequest(category, notificationType, true, recipient.adminId(), null, "ADMIN",
                    dedupeKey == null ? null : dedupeKey + ":admin:" + recipient.adminId(),
                    title, message, vars, relatedEntityType, relatedEntityId,
                    recipient.email(), recipient.mobile()));
        }
    }

    public DeliveryResponse manualRetry(UUID actorId, UUID deliveryId) {
        DeliveryRow row = loadRow(deliveryId);
        if ("SENT".equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "DELIVERY_ALREADY_SENT",
                    "Notification was already delivered.");
        }
        auditDelivery(deliveryId, "MANUAL_RETRY", actorId, "Manual retry requested.");
        return attempt(deliveryId);
    }

    @Scheduled(fixedDelayString = "${revocart.notifications.retry-scan-ms:60000}")
    public void retryDueDeliveries() {
        List<UUID> due = jdbc.query("""
                SELECT id FROM notification_deliveries
                WHERE status IN ('PENDING', 'RETRY_SCHEDULED')
                  AND (next_retry_at IS NULL OR next_retry_at <= NOW())
                ORDER BY created_at ASC LIMIT 50
                """, (rs, n) -> rs.getObject("id", UUID.class));
        for (UUID id : due) {
            try {
                attempt(id);
            } catch (RuntimeException ex) {
                log.warn("Notification retry failed for delivery {}", id, ex);
            }
        }
    }

    private DeliveryResponse attempt(UUID id) {
        DeliveryRow row = loadRow(id);
        if ("SENT".equals(row.status())) {
            return toResponse(row);
        }
        String failure = send(row);
        int attempts = row.attemptCount() + 1;
        if (failure == null) {
            jdbc.update("""
                    UPDATE notification_deliveries
                    SET status = 'SENT', attempt_count = ?, last_failure_reason = NULL, next_retry_at = NULL,
                        sent_at = COALESCE(sent_at, NOW()), updated_at = NOW()
                    WHERE id = ?
                    """, attempts, id);
        } else if (attempts >= row.maxRetries()) {
            jdbc.update("""
                    UPDATE notification_deliveries
                    SET status = 'ESCALATED', attempt_count = ?, last_failure_reason = ?, next_retry_at = NULL,
                        escalation_level = escalation_level + 1, escalated_at = COALESCE(escalated_at, NOW()),
                        updated_at = NOW()
                    WHERE id = ?
                    """, attempts, truncate(failure, 1000), id);
            escalate(row, failure);
        } else {
            long delay = row.retryIntervalSeconds();
            if (delay > 0 && properties.getBackoffMultiplier() > 1) {
                delay = Math.round(delay * Math.pow(properties.getBackoffMultiplier(), Math.max(0, attempts - 1)));
            }
            jdbc.update("""
                    UPDATE notification_deliveries
                    SET status = 'RETRY_SCHEDULED', attempt_count = ?, last_failure_reason = ?,
                        next_retry_at = NOW() + (? * INTERVAL '1 second'), updated_at = NOW()
                    WHERE id = ?
                    """, attempts, truncate(failure, 1000), delay, id);
        }
        return toResponse(loadRow(id));
    }

    private void escalate(DeliveryRow row, String failure) {
        List<AdminRecipient> recipients = jdbc.query("""
                SELECT admin_id, email, mobile FROM notification_admin_recipients
                WHERE event_category = ? AND active = TRUE
                """, (rs, n) -> new AdminRecipient(rs.getObject("admin_id", UUID.class),
                rs.getString("email"), rs.getString("mobile")), row.eventCategory());
        for (AdminRecipient recipient : recipients) {
            if (recipient.email() == null && recipient.mobile() == null) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO notification_deliveries (id, delivery_reference, event_category, notification_type,
                        critical, user_id, recipient_address, channel, subject, body, status, attempt_count,
                        max_retries, retry_interval_seconds, escalation_level, dedupe_key, related_entity_type,
                        related_entity_id, created_at, updated_at, sent_at)
                    VALUES (?, ?, 'NOTIFICATION_ESCALATION', 'ESCALATION', TRUE, ?, ?, ?, ?, ?, 'PENDING', 0,
                            ?, ?, 1, ?, 'NOTIFICATION_DELIVERY', ?, NOW(), NOW(), NULL)
                    """, UUID.randomUUID(), reference("RC-ESC"), recipient.adminId(),
                    recipient.email() != null ? recipient.email() : recipient.mobile(),
                    recipient.email() != null ? "EMAIL" : "SMS",
                    "Notification delivery escalation", "Delivery " + row.deliveryReference()
                            + " was escalated after retry exhaustion. Reason: " + failure,
                    properties.getMaxRetries(), properties.getRetryIntervalSeconds(),
                    "ESCALATION:" + row.id() + ":" + recipient.adminId(), row.id());
        }
    }

    private String send(DeliveryRow row) {
        if ("IN_APP".equals(row.channel())) {
            return null;
        }
        if (row.recipientAddress() == null || row.recipientAddress().isBlank()) {
            return "Recipient address is unavailable for channel " + row.channel() + ".";
        }
        try {
            if ("EMAIL".equals(row.channel())) {
                if (isBlank(properties.getEmailGatewayUrl())) {
                    return "Email delivery gateway is not configured.";
                }
                gatewayClient.post().uri(properties.getEmailGatewayUrl())
                        .headers(h -> {
                            if (!isBlank(properties.getGatewayApiKey())) {
                                h.setBearerAuth(properties.getGatewayApiKey());
                            }
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("from", properties.getFromEmail(), "to", row.recipientAddress(),
                                "subject", row.subject() == null ? "RevoCart notification" : row.subject(),
                                "text", row.body(), "idempotencyKey", row.deliveryReference()))
                        .retrieve().toBodilessEntity();
                return null;
            }
            if ("SMS".equals(row.channel())) {
                if (isBlank(properties.getSmsGatewayUrl())) {
                    return "SMS delivery gateway is not configured.";
                }
                gatewayClient.post().uri(properties.getSmsGatewayUrl())
                        .headers(h -> {
                            if (!isBlank(properties.getGatewayApiKey())) {
                                h.setBearerAuth(properties.getGatewayApiKey());
                            }
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("from", properties.getFromSms(), "to", row.recipientAddress(),
                                "message", row.body(), "idempotencyKey", row.deliveryReference()))
                        .retrieve().toBodilessEntity();
                return null;
            }
            return "Unsupported notification channel.";
        } catch (RestClientResponseException ex) {
            return "Gateway rejected delivery with status " + ex.getStatusCode().value() + ".";
        } catch (ResourceAccessException ex) {
            return "Delivery gateway is unavailable.";
        } catch (RuntimeException ex) {
            return "Unexpected delivery failure.";
        }
    }

    private boolean isEnabled(DispatchRequest request, String category, String channel) {
        if (request.critical()) {
            return true;
        }
        List<Boolean> prefs = jdbc.query("""
                SELECT enabled FROM notification_preferences
                WHERE principal_id = ? AND principal_type = ? AND event_category = ? AND channel = ?
                """, (rs, n) -> rs.getBoolean("enabled"),
                request.userId(), request.principalType() == null ? "BUYER" : request.principalType(),
                category, channel);
        return prefs.isEmpty() || prefs.get(0);
    }

    private String resolveRecipient(DispatchRequest request, String channel, Map<String, Object> vars) {
        if ("IN_APP".equals(channel)) {
            return request.userId() == null ? null : request.userId().toString();
        }
        if ("EMAIL".equals(channel)) {
            if (!isBlank(request.recipientEmail())) {
                return request.recipientEmail().trim();
            }
            for (String key : List.of("recipientEmail", "email", "buyerEmail")) {
                Object value = vars.get(key);
                if (value != null && !String.valueOf(value).isBlank()) {
                    return String.valueOf(value).trim();
                }
            }
            return null;
        }
        if (!isBlank(request.recipientMobile())) {
            return request.recipientMobile().trim();
        }
        for (String key : List.of("recipientMobile", "mobile", "buyerMobile", "phone")) {
            Object value = vars.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return null;
    }

    private String render(String template, Map<String, Object> variables) {
        if (template == null) {
            return "";
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            Object value = variables.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : String.valueOf(value)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private TemplateRow findTemplate(String category, String channel) {
        List<TemplateRow> rows = jdbc.query("""
                SELECT template_key, subject_template, body_template FROM notification_templates
                WHERE active = TRUE AND channel = ?
                  AND (UPPER(event_category) = ? OR UPPER(template_key) = ?)
                ORDER BY CASE WHEN UPPER(event_category) = ? THEN 0 ELSE 1 END, updated_at DESC
                LIMIT 1
                """, (rs, n) -> new TemplateRow(rs.getString("template_key"),
                rs.getString("subject_template"), rs.getString("body_template")),
                channel, category, category + "_" + channel, category);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Transactional
    public TemplateResponse createTemplate(UUID actorId, TemplateRequest request) {
        validateTemplate(request);
        String channel = request.channel().trim().toUpperCase(Locale.ROOT);
        String key = request.templateKey().trim();
        Long exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification_templates WHERE template_key = ? AND channel = ?",
                Long.class, key, channel);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TEMPLATE_EXISTS",
                    "A template with this key and channel already exists.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO notification_templates (id, template_key, name, channel, event_category,
                    subject_template, body_template, critical, active, current_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, 1, NOW(), NOW())
                """, id, key, request.name().trim(), channel, request.eventCategory().trim().toUpperCase(Locale.ROOT),
                blankToNull(request.subjectTemplate()), request.bodyTemplate().trim(),
                request.critical() != null && request.critical());
        insertTemplateVersion(id, 1, request, actorId, "Initial version.");
        templateAudit(id, "CREATED", 1, actorId, "Template created.");
        return getTemplate(id);
    }

    @Transactional
    public TemplateResponse updateTemplate(UUID actorId, UUID templateId, TemplateRequest request) {
        validateTemplate(request);
        TemplateResponse current = getTemplate(templateId);
        int nextVersion = current.currentVersion() + 1;
        jdbc.update("""
                UPDATE notification_templates
                SET name = ?, event_category = ?, subject_template = ?, body_template = ?, critical = ?,
                    active = ?, current_version = ?, updated_at = NOW()
                WHERE id = ?
                """, request.name().trim(), request.eventCategory().trim().toUpperCase(Locale.ROOT),
                blankToNull(request.subjectTemplate()), request.bodyTemplate().trim(),
                request.critical() != null && request.critical(),
                request.active() == null || request.active(), nextVersion, templateId);
        insertTemplateVersion(templateId, nextVersion, request, actorId, request.changeNote());
        templateAudit(templateId, "VERSION_CREATED", nextVersion, actorId,
                request.changeNote() == null ? "Template updated." : request.changeNote());
        return getTemplate(templateId);
    }

    @Transactional
    public TemplateResponse setTemplateActive(UUID actorId, UUID templateId, boolean active, String note) {
        getTemplate(templateId);
        jdbc.update("UPDATE notification_templates SET active = ?, updated_at = NOW() WHERE id = ?",
                active, templateId);
        templateAudit(templateId, active ? "ACTIVATED" : "DEACTIVATED", null, actorId,
                note == null ? "Template activation changed." : note);
        return getTemplate(templateId);
    }

    @Transactional(readOnly = true)
    public List<TemplateResponse> listTemplates() {
        return jdbc.query("SELECT * FROM notification_templates ORDER BY template_key, channel",
                (rs, n) -> mapTemplate(rs));
    }

    @Transactional(readOnly = true)
    public TemplateResponse getTemplate(UUID id) {
        List<TemplateResponse> rows = jdbc.query("SELECT * FROM notification_templates WHERE id = ?",
                (rs, n) -> mapTemplate(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TEMPLATE_NOT_FOUND", "Notification template was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplateVersions(UUID templateId) {
        getTemplate(templateId);
        return jdbc.query("""
                SELECT version, subject_template, body_template, change_note, created_by, created_at
                FROM notification_template_versions WHERE template_id = ? ORDER BY version DESC
                """, (rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", rs.getInt("version"));
            row.put("subjectTemplate", rs.getString("subject_template"));
            row.put("bodyTemplate", rs.getString("body_template"));
            row.put("changeNote", rs.getString("change_note"));
            row.put("createdBy", rs.getObject("created_by", UUID.class));
            row.put("createdAt", toInstant(rs.getTimestamp("created_at")));
            return row;
        }, templateId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplateAudit(UUID templateId) {
        getTemplate(templateId);
        return jdbc.query("""
                SELECT action, version, actor_id, details, created_at FROM notification_template_audit
                WHERE template_id = ? ORDER BY created_at DESC
                """, (rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("action", rs.getString("action"));
            row.put("version", rs.getObject("version"));
            row.put("actorId", rs.getObject("actor_id", UUID.class));
            row.put("details", rs.getString("details"));
            row.put("createdAt", toInstant(rs.getTimestamp("created_at")));
            return row;
        }, templateId);
    }

    @Transactional
    public PreferenceResponse savePreference(UUID principalId, String principalType, PreferenceRequest request) {
        if (request.eventCategory() == null || request.eventCategory().isBlank()
                || request.channel() == null || request.enabled() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Event category, channel and enabled flag are required.");
        }
        String channel = request.channel().trim().toUpperCase(Locale.ROOT);
        if (!CHANNELS.contains(channel)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHANNEL", "Channel must be EMAIL, SMS or IN_APP.");
        }
        String category = request.eventCategory().trim().toUpperCase(Locale.ROOT);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO notification_preferences (id, principal_id, principal_type, event_category, channel,
                                                      enabled, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                ON CONFLICT (principal_id, principal_type, event_category, channel)
                DO UPDATE SET enabled = EXCLUDED.enabled, updated_at = NOW()
                """, id, principalId, principalType, category, channel, request.enabled());
        List<PreferenceResponse> rows = jdbc.query("""
                SELECT * FROM notification_preferences
                WHERE principal_id = ? AND principal_type = ? AND event_category = ? AND channel = ?
                """, (rs, n) -> mapPreference(rs), principalId, principalType, category, channel);
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<PreferenceResponse> listPreferences(UUID principalId, String principalType) {
        return jdbc.query("""
                SELECT * FROM notification_preferences WHERE principal_id = ? AND principal_type = ?
                ORDER BY event_category, channel
                """, (rs, n) -> mapPreference(rs), principalId, principalType);
    }

    @Transactional
    public AdminRecipientResponse saveAdminRecipient(UUID adminId, UUID actorId, AdminRecipientRequest request) {
        if (request.eventCategory() == null || request.eventCategory().isBlank()
                || (isBlank(request.email()) && isBlank(request.mobile()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Event category and at least one recipient address are required.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO notification_admin_recipients (id, admin_id, event_category, email, mobile, active, created_at)
                VALUES (?, ?, ?, ?, ?, TRUE, NOW())
                ON CONFLICT (admin_id, event_category)
                DO UPDATE SET email = EXCLUDED.email, mobile = EXCLUDED.mobile, active = TRUE
                """, id, adminId, request.eventCategory().trim().toUpperCase(Locale.ROOT),
                blankToNull(request.email()), blankToNull(request.mobile()));
        List<AdminRecipientResponse> rows = jdbc.query("""
                SELECT * FROM notification_admin_recipients WHERE admin_id = ? AND event_category = ?
                """, (rs, n) -> mapAdminRecipientRow(rs), adminId,
                request.eventCategory().trim().toUpperCase(Locale.ROOT));
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<AdminRecipientResponse> listAdminRecipients(UUID adminId) {
        return jdbc.query("""
                SELECT * FROM notification_admin_recipients WHERE admin_id = ? ORDER BY event_category
                """, (rs, n) -> mapAdminRecipientRow(rs), adminId);
    }

    @Transactional(readOnly = true)
    public PageResponse<DeliveryResponse> listDeliveries(String status, String channel, String category,
                                                         UUID userId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!isBlank(status)) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if (!DELIVERY_STATUSES.contains(normalized)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Unsupported delivery status.");
            }
            where.append(" AND status = ?");
            params.add(normalized);
        }
        if (!isBlank(channel)) {
            where.append(" AND channel = ?");
            params.add(channel.trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(category)) {
            where.append(" AND event_category = ?");
            params.add(category.trim().toUpperCase(Locale.ROOT));
        }
        if (userId != null) {
            where.append(" AND user_id = ?");
            params.add(userId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries" + where,
                Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<DeliveryResponse> content = jdbc.query(
                "SELECT * FROM notification_deliveries" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapDelivery(rs), pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID id) {
        return toResponse(loadRow(id));
    }

    private void insertTemplateVersion(UUID templateId, int version, TemplateRequest request, UUID actorId, String note) {
        jdbc.update("""
                INSERT INTO notification_template_versions (id, template_id, version, subject_template,
                    body_template, change_note, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), templateId, version, blankToNull(request.subjectTemplate()),
                request.bodyTemplate().trim(), note, actorId);
    }

    private void templateAudit(UUID templateId, String action, Integer version, UUID actorId, String details) {
        jdbc.update("""
                INSERT INTO notification_template_audit (id, template_id, action, version, actor_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), templateId, action, version, actorId, details);
    }

    private void auditDelivery(UUID deliveryId, String action, UUID actorId, String details) {
        // Delivery log rows are permanent and read-only to admins; operational audit is captured in application logs.
        log.info("Notification delivery {} {} by actor {}: {}", deliveryId, action, actorId, details);
    }

    private void validateTemplate(TemplateRequest request) {
        if (request == null || isBlank(request.templateKey()) || isBlank(request.name())
                || isBlank(request.channel()) || isBlank(request.eventCategory()) || isBlank(request.bodyTemplate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Template key, name, channel, event category and body are required.");
        }
        if (!CHANNELS.contains(request.channel().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHANNEL", "Channel must be EMAIL, SMS or IN_APP.");
        }
    }

    private DeliveryRow loadRow(UUID id) {
        List<DeliveryRow> rows = jdbc.query("SELECT * FROM notification_deliveries WHERE id = ?",
                (rs, n) -> mapRow(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "Notification delivery was not found.");
        }
        return rows.get(0);
    }

    private DeliveryResponse getById(UUID id) {
        return toResponse(loadRow(id));
    }

    private DeliveryRow mapRow(ResultSet rs) throws SQLException {
        return new DeliveryRow(
                rs.getObject("id", UUID.class), rs.getString("delivery_reference"),
                rs.getString("template_key"), rs.getString("event_category"),
                rs.getString("notification_type"), rs.getBoolean("critical"),
                rs.getObject("user_id", UUID.class), rs.getString("recipient_address"),
                rs.getString("channel"), rs.getString("subject"), rs.getString("body"),
                rs.getString("status"), rs.getInt("attempt_count"), rs.getInt("max_retries"),
                rs.getInt("retry_interval_seconds"), toInstant(rs.getTimestamp("next_retry_at")),
                rs.getString("last_failure_reason"), rs.getInt("escalation_level"),
                toInstant(rs.getTimestamp("escalated_at")), rs.getString("dedupe_key"),
                rs.getString("related_entity_type"), rs.getObject("related_entity_id", UUID.class),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")),
                toInstant(rs.getTimestamp("sent_at")));
    }

    private DeliveryResponse mapDelivery(ResultSet rs) throws SQLException {
        return toResponse(mapRow(rs));
    }

    private DeliveryResponse toResponse(DeliveryRow row) {
        return new DeliveryResponse(row.id(), row.deliveryReference(), row.templateKey(), row.eventCategory(),
                row.notificationType(), row.critical(), row.userId(), row.recipientAddress(), row.channel(),
                row.subject(), row.body(), row.status(), row.attemptCount(), row.maxRetries(),
                row.retryIntervalSeconds(), row.nextRetryAt(), row.lastFailureReason(), row.escalationLevel(),
                row.escalatedAt(), row.dedupeKey(), row.relatedEntityType(), row.relatedEntityId(),
                row.createdAt(), row.updatedAt(), row.sentAt());
    }

    private TemplateResponse mapTemplate(ResultSet rs) throws SQLException {
        return new TemplateResponse(rs.getObject("id", UUID.class), rs.getString("template_key"),
                rs.getString("name"), rs.getString("channel"), rs.getString("event_category"),
                rs.getString("subject_template"), rs.getString("body_template"), rs.getBoolean("critical"),
                rs.getBoolean("active"), rs.getInt("current_version"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    private PreferenceResponse mapPreference(ResultSet rs) throws SQLException {
        return new PreferenceResponse(rs.getObject("id", UUID.class), rs.getObject("principal_id", UUID.class),
                rs.getString("principal_type"), rs.getString("event_category"), rs.getString("channel"),
                rs.getBoolean("enabled"), toInstant(rs.getTimestamp("updated_at")));
    }

    private AdminRecipientResponse mapAdminRecipientRow(ResultSet rs) throws SQLException {
        return new AdminRecipientResponse(rs.getObject("id", UUID.class), rs.getObject("admin_id", UUID.class),
                rs.getString("event_category"), rs.getString("email"), rs.getString("mobile"),
                rs.getBoolean("active"));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record TemplateRow(String templateKey, String subjectTemplate, String bodyTemplate) {
    }

    private record AdminRecipient(UUID adminId, String email, String mobile) {
    }

    private record DeliveryRow(UUID id, String deliveryReference, String templateKey, String eventCategory,
                               String notificationType, boolean critical, UUID userId, String recipientAddress,
                               String channel, String subject, String body, String status, int attemptCount,
                               int maxRetries, int retryIntervalSeconds, Instant nextRetryAt,
                               String lastFailureReason, int escalationLevel, Instant escalatedAt,
                               String dedupeKey, String relatedEntityType, UUID relatedEntityId,
                               Instant createdAt, Instant updatedAt, Instant sentAt) {
    }

    public record DispatchRequest(String eventCategory, String notificationType, boolean critical,
                                  UUID userId, UUID adminId, String principalType, String dedupeKey,
                                  String title, String message, Map<String, Object> variables,
                                  String relatedEntityType, UUID relatedEntityId,
                                  String recipientEmail, String recipientMobile) {
    }

    public record DeliveryResponse(UUID id, String deliveryReference, String templateKey, String eventCategory,
                                   String notificationType, boolean critical, UUID userId, String recipientAddress,
                                   String channel, String subject, String body, String status, int attemptCount,
                                   int maxRetries, int retryIntervalSeconds, Instant nextRetryAt,
                                   String lastFailureReason, int escalationLevel, Instant escalatedAt,
                                   String dedupeKey, String relatedEntityType, UUID relatedEntityId,
                                   Instant createdAt, Instant updatedAt, Instant sentAt) {
    }

    public record TemplateRequest(String templateKey, String name, String channel, String eventCategory,
                                  String subjectTemplate, String bodyTemplate, Boolean critical,
                                  Boolean active, String changeNote) {
    }

    public record TemplateResponse(UUID id, String templateKey, String name, String channel,
                                   String eventCategory, String subjectTemplate, String bodyTemplate,
                                   boolean critical, boolean active, int currentVersion,
                                   Instant createdAt, Instant updatedAt) {
    }

    public record PreferenceRequest(String eventCategory, String channel, Boolean enabled) {
    }

    public record PreferenceResponse(UUID id, UUID principalId, String principalType, String eventCategory,
                                     String channel, boolean enabled, Instant updatedAt) {
    }

    public record AdminRecipientRequest(String eventCategory, String email, String mobile) {
    }

    public record AdminRecipientResponse(UUID id, UUID adminId, String eventCategory, String email,
                                         String mobile, boolean active) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
