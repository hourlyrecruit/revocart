package com.revocart.supportnotification.service;

import com.revocart.supportnotification.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

@Service
public class SupportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final Set<String> CATEGORIES = Set.of("ORDER", "PAYMENT", "SELLING", "ACCOUNT", "PRODUCT", "OTHER");

    private final JdbcTemplate jdbc;
    private final NotificationService notificationService;

    public SupportService(JdbcTemplate jdbc, NotificationService notificationService) {
        this.jdbc = jdbc;
        this.notificationService = notificationService;
    }

    @Transactional
    public TicketDetail createTicket(UUID userId, CreateTicketRequest request) {
        if (request.subject() == null || request.subject().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Subject is required.");
        }
        if (request.description() == null || request.description().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Description is required.");
        }
        String category = request.category() == null || request.category().isBlank()
                ? "OTHER" : request.category().trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(category)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_CATEGORY",
                    "Category must be ORDER, PAYMENT, SELLING, ACCOUNT, PRODUCT or OTHER.");
        }
        UUID id = UUID.randomUUID();
        String reference = "RC-SUP-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO support_tickets (id, ticket_reference, user_id, subject, category, description,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'OPEN', NOW(), NOW())
                """, id, reference, userId, request.subject().trim(), category, request.description().trim());
        jdbc.update("""
                INSERT INTO support_ticket_messages (id, ticket_id, author_id, author_role, message, internal, created_at)
                VALUES (?, ?, ?, 'BUYER', ?, FALSE, NOW())
                """, UUID.randomUUID(), id, userId, request.description().trim());
        return getOwn(userId, id);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> listOwn(UUID userId, String status, int page, int size) {
        return list(userId, status, null, page, size);
    }

    @Transactional(readOnly = true)
    public TicketDetail getOwn(UUID userId, UUID id) {
        TicketRow row = loadRow(id);
        if (!row.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Support ticket was not found.");
        }
        return loadDetail(row, false);
    }

    @Transactional
    public TicketDetail addOwnMessage(UUID userId, UUID id, String message) {
        if (message == null || message.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Message is required.");
        }
        TicketRow row = loadRow(id);
        if (!row.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Support ticket was not found.");
        }
        if (Set.of("CLOSED", "RESOLVED").contains(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "TICKET_CLOSED", "This ticket is already resolved or closed.");
        }
        insertMessage(id, userId, "BUYER", message.trim(), false);
        jdbc.update("UPDATE support_tickets SET updated_at = NOW(), status = CASE WHEN status = 'OPEN' THEN 'OPEN' ELSE status END WHERE id = ?", id);
        return loadDetail(loadRow(id), false);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> listAdmin(String status, String query, int page, int size) {
        return list(null, status, query, page, size);
    }

    @Transactional(readOnly = true)
    public TicketDetail getAdmin(UUID id) {
        return loadDetail(loadRow(id), true);
    }

    @Transactional
    public TicketDetail updateStatusAdmin(UUID actorId, UUID id, String targetStatus, String note) {
        TicketRow row = loadRow(id);
        String target = targetStatus == null ? "" : targetStatus.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TICKET_STATUS",
                    "Status must be OPEN, IN_PROGRESS, RESOLVED or CLOSED.");
        }
        if (target.equals("CLOSED") && "OPEN".equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_TICKET_TRANSITION",
                    "Move the ticket to IN_PROGRESS or RESOLVED before closing it.");
        }
        jdbc.update("""
                UPDATE support_tickets SET status = ?, updated_at = NOW(),
                    resolved_at = CASE WHEN ? IN ('RESOLVED', 'CLOSED') THEN COALESCE(resolved_at, NOW()) ELSE NULL END
                WHERE id = ?
                """, target, target, id);
        if (note != null && !note.isBlank()) {
            insertMessage(id, actorId, "ADMIN", note.trim(), target.equals("CLOSED") || target.equals("RESOLVED"));
        }
        notificationService.createInternal(new NotificationService.CreateNotificationRequest(
                row.userId(), "SUPPORT_" + target, "Support ticket " + row.ticketReference() + " updated",
                "Your support ticket status is now " + target + ".", "SUPPORT_TICKET", id));
        return loadDetail(loadRow(id), true);
    }

    @Transactional
    public TicketDetail addAdminMessage(UUID actorId, UUID id, String message, boolean internal) {
        if (message == null || message.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Message is required.");
        }
        TicketRow row = loadRow(id);
        if (row.status().equals("CLOSED")) {
            throw new ApiException(HttpStatus.CONFLICT, "TICKET_CLOSED", "Closed tickets cannot receive messages.");
        }
        insertMessage(id, actorId, "ADMIN", message.trim(), internal);
        if (!internal && "OPEN".equals(row.status())) {
            jdbc.update("UPDATE support_tickets SET status = 'IN_PROGRESS', updated_at = NOW() WHERE id = ?", id);
        } else {
            jdbc.update("UPDATE support_tickets SET updated_at = NOW() WHERE id = ?", id);
        }
        if (!internal) {
            notificationService.createInternal(new NotificationService.CreateNotificationRequest(
                    row.userId(), "SUPPORT_REPLY", "Support replied to " + row.ticketReference(),
                    "You have a new reply on your support ticket.", "SUPPORT_TICKET", id));
        }
        return loadDetail(loadRow(id), true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM support_tickets", Long.class);
        Long open = jdbc.queryForObject("SELECT COUNT(*) FROM support_tickets WHERE status IN ('OPEN', 'IN_PROGRESS')", Long.class);
        Long resolved = jdbc.queryForObject("SELECT COUNT(*) FROM support_tickets WHERE status IN ('RESOLVED', 'CLOSED')", Long.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalTickets", total == null ? 0 : total);
        result.put("openTickets", open == null ? 0 : open);
        result.put("resolvedTickets", resolved == null ? 0 : resolved);
        return result;
    }

    private PageResponse<TicketSummary> list(UUID userId, String status, String query, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (userId != null) {
            where.append(" AND user_id = ?");
            params.add(userId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(ticket_reference) LIKE ? OR LOWER(subject) LIKE ? OR LOWER(category) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM support_tickets" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<TicketSummary> content = jdbc.query(
                "SELECT * FROM support_tickets" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> new TicketSummary(
                        rs.getObject("id", UUID.class), rs.getString("ticket_reference"),
                        rs.getObject("user_id", UUID.class), rs.getString("subject"),
                        rs.getString("category"), rs.getString("description"), rs.getString("status"),
                        toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")),
                        toInstant(rs.getTimestamp("resolved_at"))),
                pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    private TicketDetail loadDetail(TicketRow row, boolean includeInternal) {
        String sql = "SELECT * FROM support_ticket_messages WHERE ticket_id = ?"
                + (includeInternal ? "" : " AND internal = FALSE") + " ORDER BY created_at ASC";
        List<MessageResponse> messages = jdbc.query(sql, (rs, n) -> new MessageResponse(
                rs.getObject("id", UUID.class), rs.getObject("author_id", UUID.class),
                rs.getString("author_role"), rs.getString("message"), rs.getBoolean("internal"),
                toInstant(rs.getTimestamp("created_at"))), row.id());
        return new TicketDetail(row.id(), row.ticketReference(), row.userId(), row.subject(), row.category(),
                row.description(), row.status(), row.createdAt(), row.updatedAt(), row.resolvedAt(), messages);
    }

    private TicketRow loadRow(UUID id) {
        List<TicketRow> rows = jdbc.query("SELECT * FROM support_tickets WHERE id = ?",
                (rs, n) -> new TicketRow(
                        rs.getObject("id", UUID.class), rs.getString("ticket_reference"),
                        rs.getObject("user_id", UUID.class), rs.getString("subject"),
                        rs.getString("category"), rs.getString("description"), rs.getString("status"),
                        toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")),
                        toInstant(rs.getTimestamp("resolved_at"))), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Support ticket was not found.");
        }
        return rows.get(0);
    }

    private void insertMessage(UUID ticketId, UUID authorId, String role, String message, boolean internal) {
        jdbc.update("""
                INSERT INTO support_ticket_messages (id, ticket_id, author_id, author_role, message, internal, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), ticketId, authorId, role, message, internal);
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record TicketRow(UUID id, String ticketReference, UUID userId, String subject, String category,
                             String description, String status, Instant createdAt, Instant updatedAt,
                             Instant resolvedAt) {
    }

    public record CreateTicketRequest(String subject, String category, String description) {
    }

    public record AddMessageRequest(String message, Boolean internal) {
    }

    public record UpdateStatusRequest(String status, String note) {
    }

    public record TicketSummary(UUID id, String ticketReference, UUID userId, String subject, String category,
                                String description, String status, Instant createdAt, Instant updatedAt,
                                Instant resolvedAt) {
    }

    public record MessageResponse(UUID id, UUID authorId, String authorRole, String message, boolean internal,
                                  Instant createdAt) {
    }

    public record TicketDetail(UUID id, String ticketReference, UUID userId, String subject, String category,
                               String description, String status, Instant createdAt, Instant updatedAt,
                               Instant resolvedAt, List<MessageResponse> messages) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
