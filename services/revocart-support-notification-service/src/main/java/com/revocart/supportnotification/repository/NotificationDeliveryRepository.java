package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.dto.request.AdminRecipientRequest;
import com.revocart.supportnotification.dto.request.DispatchRequest;
import com.revocart.supportnotification.dto.request.PreferenceRequest;
import com.revocart.supportnotification.dto.request.TemplateRequest;
import com.revocart.supportnotification.dto.response.AdminRecipientResponse;
import com.revocart.supportnotification.dto.response.DeliveryResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.PreferenceResponse;
import com.revocart.supportnotification.dto.response.TemplateResponse;

import com.revocart.supportnotification.config.NotificationProperties;
import com.revocart.supportnotification.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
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

@Repository
public class NotificationDeliveryRepository {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryRepository.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");
    private static final Set<String> CHANNELS = Set.of("EMAIL", "SMS", "IN_APP");
    private static final Set<String> DELIVERY_STATUSES = Set.of("PENDING", "RETRY_SCHEDULED", "SENT", "FAILED", "ESCALATED");

    private final EntityManager em;
    private final NotificationProperties properties;
    private final RestClient gatewayClient;
    private final JavaMailSender mailSender;

    public NotificationDeliveryRepository(EntityManager em, NotificationProperties properties, JavaMailSender mailSender) {
        this.em = em;
        this.properties = properties;
        this.mailSender = mailSender;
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
            List<Tuple> existingRows = queryTuples(
                    "SELECT id FROM notification_deliveries WHERE dedupe_key LIKE ? ORDER BY created_at ASC",
                    dedupeKey + ":%");
            List<UUID> existingIds = new ArrayList<>();
            for (Tuple t : existingRows) existingIds.add(t.get("id", UUID.class));
            if (!existingIds.isEmpty()) {
                List<DeliveryResponse> result = new ArrayList<>();
                for (UUID eid : existingIds) result.add(getById(eid));
                return result;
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
            if (isBlank(recipient)) {
                continue;
            }
            String deliveryDedupe = dedupeKey == null ? null : dedupeKey + ":" + channel;
            UUID id = UUID.randomUUID();
            int maxRetries = Math.max(0, properties.getMaxRetries());
            long interval = Math.max(0, properties.getRetryIntervalSeconds());
            em.createNativeQuery("""
                    INSERT INTO notification_deliveries (id, delivery_reference, template_key, event_category,
                        notification_type, critical, user_id, recipient_address, channel, subject, body, status,
                        attempt_count, max_retries, retry_interval_seconds, dedupe_key, related_entity_type,
                        related_entity_id, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)
                    .setParameter(1, id).setParameter(2, reference("RC-NTF")).setParameter(3, templateKey)
                    .setParameter(4, category).setParameter(5, request.notificationType()).setParameter(6, request.critical())
                    .setParameter(7, request.userId()).setParameter(8, recipient).setParameter(9, channel)
                    .setParameter(10, subject).setParameter(11, body).setParameter(12, maxRetries)
                    .setParameter(13, interval).setParameter(14, deliveryDedupe)
                    .setParameter(15, request.relatedEntityType()).setParameter(16, request.relatedEntityId())
                    .executeUpdate();
            result.add(attempt(id));
        }
        return result;
    }

    public void dispatchAdminOperational(String eventCategory, String notificationType, String title, String message,
                                         String relatedEntityType, UUID relatedEntityId, String dedupeKey) {
        String category = eventCategory == null ? "ADMIN_OPERATIONAL"
                : eventCategory.trim().toUpperCase(Locale.ROOT);
        List<Tuple> rows = queryTuples("""
                SELECT admin_id, email, mobile FROM notification_admin_recipients
                WHERE event_category = ? AND active = TRUE
                """, category);
        List<AdminRecipient> recipients = new ArrayList<>();
        for (Tuple t : rows) {
            recipients.add(new AdminRecipient(t.get("admin_id", UUID.class), t.get("email", String.class),
                    t.get("mobile", String.class)));
        }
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
        List<Tuple> rows = queryTuples("""
                SELECT id FROM notification_deliveries
                WHERE status IN ('PENDING', 'RETRY_SCHEDULED')
                  AND (next_retry_at IS NULL OR next_retry_at <= NOW())
                ORDER BY created_at ASC LIMIT 50
                """);
        List<UUID> due = new ArrayList<>();
        for (Tuple t : rows) due.add(t.get("id", UUID.class));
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
            em.createNativeQuery("""
                    UPDATE notification_deliveries
                    SET status = 'SENT', attempt_count = ?, last_failure_reason = NULL, next_retry_at = NULL,
                        sent_at = COALESCE(sent_at, NOW()), updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, attempts).setParameter(2, id).executeUpdate();
        } else if (attempts >= row.maxRetries()) {
            em.createNativeQuery("""
                    UPDATE notification_deliveries
                    SET status = 'ESCALATED', attempt_count = ?, last_failure_reason = ?, next_retry_at = NULL,
                        escalation_level = escalation_level + 1, escalated_at = COALESCE(escalated_at, NOW()),
                        updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, attempts).setParameter(2, truncate(failure, 1000))
                    .setParameter(3, id).executeUpdate();
            escalate(row, failure);
        } else {
            long delay = row.retryIntervalSeconds();
            if (delay > 0 && properties.getBackoffMultiplier() > 1) {
                delay = Math.round(delay * Math.pow(properties.getBackoffMultiplier(), Math.max(0, attempts - 1)));
            }
            em.createNativeQuery("""
                    UPDATE notification_deliveries
                    SET status = 'RETRY_SCHEDULED', attempt_count = ?, last_failure_reason = ?,
                        next_retry_at = NOW() + (? * INTERVAL '1 second'), updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, attempts).setParameter(2, truncate(failure, 1000))
                    .setParameter(3, delay).setParameter(4, id).executeUpdate();
        }
        return toResponse(loadRow(id));
    }

    private void escalate(DeliveryRow row, String failure) {
        List<Tuple> rows = queryTuples("""
                SELECT admin_id, email, mobile FROM notification_admin_recipients
                WHERE event_category = ? AND active = TRUE
                """, row.eventCategory());
        List<AdminRecipient> recipients = new ArrayList<>();
        for (Tuple t : rows) {
            recipients.add(new AdminRecipient(t.get("admin_id", UUID.class), t.get("email", String.class),
                    t.get("mobile", String.class)));
        }
        for (AdminRecipient recipient : recipients) {
            if (recipient.email() == null && recipient.mobile() == null) {
                continue;
            }
            em.createNativeQuery("""
                    INSERT INTO notification_deliveries (id, delivery_reference, event_category, notification_type,
                        critical, user_id, recipient_address, channel, subject, body, status, attempt_count,
                        max_retries, retry_interval_seconds, escalation_level, dedupe_key, related_entity_type,
                        related_entity_id, created_at, updated_at, sent_at)
                    VALUES (?, ?, 'NOTIFICATION_ESCALATION', 'ESCALATION', TRUE, ?, ?, ?, ?, ?, 'PENDING', 0,
                            ?, ?, 1, ?, 'NOTIFICATION_DELIVERY', ?, NOW(), NOW(), NULL)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, reference("RC-ESC"))
                    .setParameter(3, recipient.adminId())
                    .setParameter(4, recipient.email() != null ? recipient.email() : recipient.mobile())
                    .setParameter(5, recipient.email() != null ? "EMAIL" : "SMS")
                    .setParameter(6, "Notification delivery escalation")
                    .setParameter(7, "Delivery " + row.deliveryReference()
                            + " was escalated after retry exhaustion. Reason: " + failure)
                    .setParameter(8, properties.getMaxRetries())
                    .setParameter(9, properties.getRetryIntervalSeconds())
                    .setParameter(10, "ESCALATION:" + row.id() + ":" + recipient.adminId())
                    .setParameter(11, row.id())
                    .executeUpdate();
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
                String from = properties.getFromEmail();
                if (isBlank(from)) {
                    return "Email sender is not configured.";
                }
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(row.recipientAddress());
                message.setSubject(row.subject() == null ? "RevoCart notification" : row.subject());
                message.setText(row.body() == null ? "" : row.body());
                mailSender.send(message);
                log.info("Notification email sent to {}", row.recipientAddress());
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
        } catch (MailException ex) {
            log.warn("Notification email delivery failed for {}: {}", row.recipientAddress(), ex.getClass().getSimpleName());
            return "Email delivery failed.";
        } catch (RuntimeException ex) {
            return "Unexpected delivery failure.";
        }
    }

    private boolean isEnabled(DispatchRequest request, String category, String channel) {
        if (request.critical()) {
            return true;
        }
        List<Tuple> rows = queryTuples("""
                SELECT enabled FROM notification_preferences
                WHERE principal_id = ? AND principal_type = ? AND event_category = ? AND channel = ?
                """, request.userId(),
                request.principalType() == null ? "BUYER" : request.principalType(),
                category, channel);
        List<Boolean> prefs = new ArrayList<>();
        for (Tuple t : rows) {
            Object v = t.get("enabled");
            prefs.add(v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v)));
        }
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
        List<Tuple> rows = queryTuples("""
                SELECT template_key, subject_template, body_template FROM notification_templates
                WHERE active = TRUE AND channel = ?
                  AND (UPPER(event_category) = ? OR UPPER(template_key) = ?)
                ORDER BY CASE WHEN UPPER(event_category) = ? THEN 0 ELSE 1 END, updated_at DESC
                LIMIT 1
                """, channel, category, category + "_" + channel, category);
        if (rows.isEmpty()) return null;
        Tuple t = rows.get(0);
        return new TemplateRow(t.get("template_key", String.class), t.get("subject_template", String.class),
                t.get("body_template", String.class));
    }

    @Transactional
    public TemplateResponse createTemplate(UUID actorId, TemplateRequest request) {
        validateTemplate(request);
        String channel = request.channel().trim().toUpperCase(Locale.ROOT);
        String key = request.templateKey().trim();
        Long exists = singleLong("SELECT COUNT(*) FROM notification_templates WHERE template_key = ? AND channel = ?",
                key, channel);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TEMPLATE_EXISTS",
                    "A template with this key and channel already exists.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO notification_templates (id, template_key, name, channel, event_category,
                    subject_template, body_template, critical, active, current_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE, 1, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, key).setParameter(3, request.name().trim())
                .setParameter(4, channel).setParameter(5, request.eventCategory().trim().toUpperCase(Locale.ROOT))
                .setParameter(6, blankToNull(request.subjectTemplate())).setParameter(7, request.bodyTemplate().trim())
                .setParameter(8, request.critical() != null && request.critical()).executeUpdate();
        insertTemplateVersion(id, 1, request, actorId, "Initial version.");
        templateAudit(id, "CREATED", 1, actorId, "Template created.");
        return getTemplate(id);
    }

    @Transactional
    public TemplateResponse updateTemplate(UUID actorId, UUID templateId, TemplateRequest request) {
        validateTemplate(request);
        TemplateResponse current = getTemplate(templateId);
        int nextVersion = current.currentVersion() + 1;
        em.createNativeQuery("""
                UPDATE notification_templates
                SET name = ?, event_category = ?, subject_template = ?, body_template = ?, critical = ?,
                    active = ?, current_version = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, request.name().trim())
                .setParameter(2, request.eventCategory().trim().toUpperCase(Locale.ROOT))
                .setParameter(3, blankToNull(request.subjectTemplate()))
                .setParameter(4, request.bodyTemplate().trim())
                .setParameter(5, request.critical() != null && request.critical())
                .setParameter(6, request.active() == null || request.active())
                .setParameter(7, nextVersion).setParameter(8, templateId).executeUpdate();
        insertTemplateVersion(templateId, nextVersion, request, actorId, request.changeNote());
        templateAudit(templateId, "VERSION_CREATED", nextVersion, actorId,
                request.changeNote() == null ? "Template updated." : request.changeNote());
        return getTemplate(templateId);
    }

    @Transactional
    public TemplateResponse setTemplateActive(UUID actorId, UUID templateId, boolean active, String note) {
        getTemplate(templateId);
        em.createNativeQuery("UPDATE notification_templates SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, templateId).executeUpdate();
        templateAudit(templateId, active ? "ACTIVATED" : "DEACTIVATED", null, actorId,
                note == null ? "Template activation changed." : note);
        return getTemplate(templateId);
    }

    @Transactional(readOnly = true)
    public List<TemplateResponse> listTemplates() {
        List<Tuple> rows = queryTuples("SELECT * FROM notification_templates ORDER BY template_key, channel");
        List<TemplateResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapTemplate(t));
        return result;
    }

    @Transactional(readOnly = true)
    public TemplateResponse getTemplate(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM notification_templates WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TEMPLATE_NOT_FOUND", "Notification template was not found.");
        }
        return mapTemplate(rows.get(0));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplateVersions(UUID templateId) {
        getTemplate(templateId);
        List<Tuple> rows = queryTuples("""
                SELECT version, subject_template, body_template, change_note, created_by, created_at
                FROM notification_template_versions WHERE template_id = ? ORDER BY version DESC
                """, templateId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Tuple t : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", ((Number) t.get("version")).intValue());
            row.put("subjectTemplate", t.get("subject_template", String.class));
            row.put("bodyTemplate", t.get("body_template", String.class));
            row.put("changeNote", t.get("change_note", String.class));
            row.put("createdBy", t.get("created_by", UUID.class));
            row.put("createdAt", toInstant(t.get("created_at")));
            result.add(row);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplateAudit(UUID templateId) {
        getTemplate(templateId);
        List<Tuple> rows = queryTuples("""
                SELECT action, version, actor_id, details, created_at FROM notification_template_audit
                WHERE template_id = ? ORDER BY created_at DESC
                """, templateId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Tuple t : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("action", t.get("action", String.class));
            row.put("version", t.get("version"));
            row.put("actorId", t.get("actor_id", UUID.class));
            row.put("details", t.get("details", String.class));
            row.put("createdAt", toInstant(t.get("created_at")));
            result.add(row);
        }
        return result;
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
        em.createNativeQuery("""
                INSERT INTO notification_preferences (id, principal_id, principal_type, event_category, channel,
                                                      enabled, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                ON CONFLICT (principal_id, principal_type, event_category, channel)
                DO UPDATE SET enabled = EXCLUDED.enabled, updated_at = NOW()
                """)
                .setParameter(1, id).setParameter(2, principalId).setParameter(3, principalType)
                .setParameter(4, category).setParameter(5, channel).setParameter(6, request.enabled())
                .executeUpdate();
        List<Tuple> rows = queryTuples("""
                SELECT * FROM notification_preferences
                WHERE principal_id = ? AND principal_type = ? AND event_category = ? AND channel = ?
                """, principalId, principalType, category, channel);
        List<PreferenceResponse> parsed = new ArrayList<>();
        for (Tuple t : rows) parsed.add(mapPreference(t));
        return parsed.get(0);
    }

    @Transactional(readOnly = true)
    public List<PreferenceResponse> listPreferences(UUID principalId, String principalType) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM notification_preferences WHERE principal_id = ? AND principal_type = ?
                ORDER BY event_category, channel
                """, principalId, principalType);
        List<PreferenceResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapPreference(t));
        return result;
    }

    @Transactional
    public AdminRecipientResponse saveAdminRecipient(UUID adminId, UUID actorId, AdminRecipientRequest request) {
        if (request.eventCategory() == null || request.eventCategory().isBlank()
                || (isBlank(request.email()) && isBlank(request.mobile()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Event category and at least one recipient address are required.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO notification_admin_recipients (id, admin_id, event_category, email, mobile, active, created_at)
                VALUES (?, ?, ?, ?, ?, TRUE, NOW())
                ON CONFLICT (admin_id, event_category)
                DO UPDATE SET email = EXCLUDED.email, mobile = EXCLUDED.mobile, active = TRUE
                """)
                .setParameter(1, id).setParameter(2, adminId)
                .setParameter(3, request.eventCategory().trim().toUpperCase(Locale.ROOT))
                .setParameter(4, blankToNull(request.email())).setParameter(5, blankToNull(request.mobile()))
                .executeUpdate();
        List<Tuple> rows = queryTuples("""
                SELECT * FROM notification_admin_recipients WHERE admin_id = ? AND event_category = ?
                """, adminId, request.eventCategory().trim().toUpperCase(Locale.ROOT));
        List<AdminRecipientResponse> parsed = new ArrayList<>();
        for (Tuple t : rows) parsed.add(mapAdminRecipientRow(t));
        return parsed.get(0);
    }

    @Transactional(readOnly = true)
    public List<AdminRecipientResponse> listAdminRecipients(UUID adminId) {
        List<Tuple> rows = queryTuples("""
                SELECT * FROM notification_admin_recipients WHERE admin_id = ? ORDER BY event_category
                """, adminId);
        List<AdminRecipientResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapAdminRecipientRow(t));
        return result;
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
        Long total = singleLong("SELECT COUNT(*) FROM notification_deliveries" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<Tuple> rows = queryTuples(
                "SELECT * FROM notification_deliveries" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageParams.toArray());
        List<DeliveryResponse> content = new ArrayList<>();
        for (Tuple t : rows) content.add(mapDelivery(t));
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID id) {
        return toResponse(loadRow(id));
    }

    private void insertTemplateVersion(UUID templateId, int version, TemplateRequest request, UUID actorId, String note) {
        em.createNativeQuery("""
                INSERT INTO notification_template_versions (id, template_id, version, subject_template,
                    body_template, change_note, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, templateId).setParameter(3, version)
                .setParameter(4, blankToNull(request.subjectTemplate()))
                .setParameter(5, request.bodyTemplate().trim()).setParameter(6, note)
                .setParameter(7, actorId).executeUpdate();
    }

    private void templateAudit(UUID templateId, String action, Integer version, UUID actorId, String details) {
        em.createNativeQuery("""
                INSERT INTO notification_template_audit (id, template_id, action, version, actor_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, templateId).setParameter(3, action)
                .setParameter(4, version).setParameter(5, actorId).setParameter(6, details).executeUpdate();
    }

    private void auditDelivery(UUID deliveryId, String action, UUID actorId, String details) {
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
        List<Tuple> rows = queryTuples("SELECT * FROM notification_deliveries WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "Notification delivery was not found.");
        }
        return mapRow(rows.get(0));
    }

    private DeliveryResponse getById(UUID id) {
        return toResponse(loadRow(id));
    }

    private DeliveryRow mapRow(Tuple t) {
        return new DeliveryRow(
                t.get("id", UUID.class), t.get("delivery_reference", String.class),
                t.get("template_key", String.class), t.get("event_category", String.class),
                t.get("notification_type", String.class),
                Boolean.TRUE.equals(t.get("critical")),
                t.get("user_id", UUID.class), t.get("recipient_address", String.class),
                t.get("channel", String.class), t.get("subject", String.class),
                t.get("body", String.class), t.get("status", String.class),
                ((Number) t.get("attempt_count")).intValue(),
                ((Number) t.get("max_retries")).intValue(),
                ((Number) t.get("retry_interval_seconds")).intValue(),
                toInstant(t.get("next_retry_at")),
                t.get("last_failure_reason", String.class),
                ((Number) t.get("escalation_level")).intValue(),
                toInstant(t.get("escalated_at")),
                t.get("dedupe_key", String.class), t.get("related_entity_type", String.class),
                t.get("related_entity_id", UUID.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")),
                toInstant(t.get("sent_at")));
    }

    private DeliveryResponse mapDelivery(Tuple t) {
        return toResponse(mapRow(t));
    }

    private DeliveryResponse toResponse(DeliveryRow row) {
        return new DeliveryResponse(row.id(), row.deliveryReference(), row.templateKey(), row.eventCategory(),
                row.notificationType(), row.critical(), row.userId(), row.recipientAddress(), row.channel(),
                row.subject(), row.body(), row.status(), row.attemptCount(), row.maxRetries(),
                row.retryIntervalSeconds(), row.nextRetryAt(), row.lastFailureReason(), row.escalationLevel(),
                row.escalatedAt(), row.dedupeKey(), row.relatedEntityType(), row.relatedEntityId(),
                row.createdAt(), row.updatedAt(), row.sentAt());
    }

    private TemplateResponse mapTemplate(Tuple t) {
        return new TemplateResponse(t.get("id", UUID.class), t.get("template_key", String.class),
                t.get("name", String.class), t.get("channel", String.class),
                t.get("event_category", String.class), t.get("subject_template", String.class),
                t.get("body_template", String.class),
                Boolean.TRUE.equals(t.get("critical")), Boolean.TRUE.equals(t.get("active")),
                ((Number) t.get("current_version")).intValue(),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private PreferenceResponse mapPreference(Tuple t) {
        return new PreferenceResponse(t.get("id", UUID.class), t.get("principal_id", UUID.class),
                t.get("principal_type", String.class), t.get("event_category", String.class),
                t.get("channel", String.class), Boolean.TRUE.equals(t.get("enabled")),
                toInstant(t.get("updated_at")));
    }

    private AdminRecipientResponse mapAdminRecipientRow(Tuple t) {
        return new AdminRecipientResponse(t.get("id", UUID.class), t.get("admin_id", UUID.class),
                t.get("event_category", String.class), t.get("email", String.class),
                t.get("mobile", String.class), Boolean.TRUE.equals(t.get("active")));
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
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

    private long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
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
}
