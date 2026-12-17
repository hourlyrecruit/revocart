package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.dto.request.AddMessageRequest;
import com.revocart.supportnotification.dto.request.CreateNotificationRequest;
import com.revocart.supportnotification.dto.request.CreateTicketRequest;
import com.revocart.supportnotification.dto.request.UpdateStatusRequest;
import com.revocart.supportnotification.dto.response.MessageResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.TicketDetail;
import com.revocart.supportnotification.dto.response.TicketSummary;
import com.revocart.supportnotification.service.NotificationService;

import com.revocart.supportnotification.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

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

@Repository
public class SupportRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final Set<String> CATEGORIES = Set.of("ORDER", "PAYMENT", "SELLING", "ACCOUNT", "PRODUCT", "OTHER");

    private final EntityManager em;
    private final NotificationService notificationService;

    public SupportRepository(EntityManager em, NotificationService notificationService) {
        this.em = em;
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
        em.createNativeQuery("""
                INSERT INTO support_tickets (id, ticket_reference, user_id, subject, category, description,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'OPEN', NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, reference).setParameter(3, userId)
                .setParameter(4, request.subject().trim()).setParameter(5, category)
                .setParameter(6, request.description().trim()).executeUpdate();
        em.createNativeQuery("""
                INSERT INTO support_ticket_messages (id, ticket_id, author_id, author_role, message, internal, created_at)
                VALUES (?, ?, ?, 'BUYER', ?, FALSE, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, id).setParameter(3, userId)
                .setParameter(4, request.description().trim()).executeUpdate();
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
        em.createNativeQuery("UPDATE support_tickets SET updated_at = NOW(), status = CASE WHEN status = 'OPEN' THEN 'OPEN' ELSE status END WHERE id = ?")
                .setParameter(1, id).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE support_tickets SET status = ?, updated_at = NOW(),
                    resolved_at = CASE WHEN ? IN ('RESOLVED', 'CLOSED') THEN COALESCE(resolved_at, NOW()) ELSE NULL END
                WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, target).setParameter(3, id).executeUpdate();
        if (note != null && !note.isBlank()) {
            insertMessage(id, actorId, "ADMIN", note.trim(), target.equals("CLOSED") || target.equals("RESOLVED"));
        }
        notificationService.createInternal(new CreateNotificationRequest(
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
            em.createNativeQuery("UPDATE support_tickets SET status = 'IN_PROGRESS', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, id).executeUpdate();
        } else {
            em.createNativeQuery("UPDATE support_tickets SET updated_at = NOW() WHERE id = ?")
                    .setParameter(1, id).executeUpdate();
        }
        if (!internal) {
            notificationService.createInternal(new CreateNotificationRequest(
                    row.userId(), "SUPPORT_REPLY", "Support replied to " + row.ticketReference(),
                    "You have a new reply on your support ticket.", "SUPPORT_TICKET", id));
        }
        return loadDetail(loadRow(id), true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = singleLong("SELECT COUNT(*) FROM support_tickets");
        Long open = singleLong("SELECT COUNT(*) FROM support_tickets WHERE status IN ('OPEN', 'IN_PROGRESS')");
        Long resolved = singleLong("SELECT COUNT(*) FROM support_tickets WHERE status IN ('RESOLVED', 'CLOSED')");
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
        Long total = singleLong("SELECT COUNT(*) FROM support_tickets" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<Tuple> rows = queryTuples(
                "SELECT * FROM support_tickets" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageParams.toArray());
        List<TicketSummary> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(new TicketSummary(
                    t.get("id", UUID.class), t.get("ticket_reference", String.class),
                    t.get("user_id", UUID.class), t.get("subject", String.class),
                    t.get("category", String.class), t.get("description", String.class),
                    t.get("status", String.class), toInstant(t.get("created_at")),
                    toInstant(t.get("updated_at")), toInstant(t.get("resolved_at"))));
        }
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    private TicketDetail loadDetail(TicketRow row, boolean includeInternal) {
        String sql = "SELECT * FROM support_ticket_messages WHERE ticket_id = ?"
                + (includeInternal ? "" : " AND internal = FALSE") + " ORDER BY created_at ASC";
        List<Tuple> rows = queryTuples(sql, row.id());
        List<MessageResponse> messages = new ArrayList<>();
        for (Tuple t : rows) {
            messages.add(new MessageResponse(
                    t.get("id", UUID.class), t.get("author_id", UUID.class),
                    t.get("author_role", String.class), t.get("message", String.class),
                    Boolean.TRUE.equals(t.get("internal")), toInstant(t.get("created_at"))));
        }
        return new TicketDetail(row.id(), row.ticketReference(), row.userId(), row.subject(), row.category(),
                row.description(), row.status(), row.createdAt(), row.updatedAt(), row.resolvedAt(), messages);
    }

    private TicketRow loadRow(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM support_tickets WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Support ticket was not found.");
        }
        Tuple t = rows.get(0);
        return new TicketRow(
                t.get("id", UUID.class), t.get("ticket_reference", String.class),
                t.get("user_id", UUID.class), t.get("subject", String.class),
                t.get("category", String.class), t.get("description", String.class),
                t.get("status", String.class), toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")), toInstant(t.get("resolved_at")));
    }

    private void insertMessage(UUID ticketId, UUID authorId, String role, String message, boolean internal) {
        em.createNativeQuery("""
                INSERT INTO support_ticket_messages (id, ticket_id, author_id, author_role, message, internal, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, ticketId).setParameter(3, authorId)
                .setParameter(4, role).setParameter(5, message).setParameter(6, internal).executeUpdate();
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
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

    private record TicketRow(UUID id, String ticketReference, UUID userId, String subject, String category,
                             String description, String status, Instant createdAt, Instant updatedAt,
                             Instant resolvedAt) {
    }
}
