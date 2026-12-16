package com.revocart.operations.service;

import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AppointmentService {

    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Kolkata");
    private static final Set<String> VISIT_TYPES = Set.of("HOME_VISIT", "STORE_VISIT");
    private static final Set<String> STATUSES = Set.of("SCHEDULED", "COMPLETED", "CANCELLED", "MISSED");

    private final JdbcTemplate jdbc;
    private final StoreService storeService;

    public AppointmentService(JdbcTemplate jdbc, StoreService storeService) {
        this.jdbc = jdbc;
        this.storeService = storeService;
    }

    @Transactional
    public AppointmentResponse upsertInternal(UpsertAppointmentRequest request) {
        if (request.sellingRequestId() == null || request.customerId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Selling request and customer are required.");
        }
        String visitType = normalizeVisitType(request.visitType());
        Instant start = request.scheduledStart();
        if (start == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Visit start time is required.");
        }
        List<UUID> existingIds = jdbc.query(
                "SELECT id FROM appointments WHERE selling_request_id = ?",
                (rs, n) -> rs.getObject("id", UUID.class), request.sellingRequestId());
        if (!existingIds.isEmpty()) {
            AppointmentRow existing = loadRow(existingIds.get(0));
            Instant end = request.scheduledEnd() != null ? request.scheduledEnd()
                    : start.plusSeconds(defaultDurationMinutes(existing.storeId()) * 60L);
            boolean same = existing.scheduledStart().equals(start)
                    && (existing.storeId() == null ? request.storeId() == null
                    : existing.storeId().equals(request.storeId()));
            if (same) {
                return getInternal(existing.id());
            }
            return rescheduleInternal(existing.id(), new RescheduleRequest(start, end, request.storeId(),
                    request.addressLine1(), request.addressLine2(), request.city(), request.state(),
                    request.pincode(), request.notes(), request.reason(), request.actorId(),
                    request.actorRole() == null ? "ADMIN" : request.actorRole(), request.customerName(),
                    request.customerPhone(), request.sellingRequestReference()), true);
        }

        UUID storeId = "STORE_VISIT".equals(visitType) ? requireStore(request.storeId()) : null;
        if ("STORE_VISIT".equals(visitType) && storeId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "A store is required for store visits.");
        }
        if ("HOME_VISIT".equals(visitType)) {
            require(request.addressLine1(), "Home visit address is required.");
            require(request.city(), "City is required for home visits.");
            require(request.state(), "State is required for home visits.");
            require(request.pincode(), "Pincode is required for home visits.");
        }
        Instant end = request.scheduledEnd() != null ? request.scheduledEnd()
                : start.plusSeconds(defaultDurationMinutes(storeId) * 60L);
        validateTimes(start, end);
        validateSlotAvailability(visitType, storeId, request.customerId(), request.pincode(), start, end, null);

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO appointments (id, selling_request_id, customer_id, store_id, visit_type,
                    scheduled_start, scheduled_end, status, address_line1, address_line2, city, state,
                    pincode, notes, reschedule_count, created_by, created_at, updated_at,
                    selling_request_reference, customer_name, customer_phone)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'SCHEDULED', ?, ?, ?, ?, ?, ?, 0, ?, NOW(), NOW(), ?, ?, ?)
                """,
                id, request.sellingRequestId(), request.customerId(), storeId, visitType,
                Timestamp.from(start), Timestamp.from(end),
                blankToNull(request.addressLine1()), blankToNull(request.addressLine2()),
                blankToNull(request.city()), blankToNull(request.state()), blankToNull(request.pincode()),
                blankToNull(request.notes()), request.actorId(),
                blankToNull(request.sellingRequestReference()), blankToNull(request.customerName()),
                blankToNull(request.customerPhone()));
        insertHistory(id, "CREATED", null, start, null, storeId, "Appointment created.",
                request.actorId(), request.actorRole() == null ? "BUYER" : request.actorRole());
        return getInternal(id);
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getInternal(UUID id) {
        return loadFull(id, null);
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getByRequestInternal(UUID sellingRequestId) {
        List<UUID> ids = jdbc.query("SELECT id FROM appointments WHERE selling_request_id = ?",
                (rs, n) -> rs.getObject("id", UUID.class), sellingRequestId);
        if (ids.isEmpty()) {
            return null;
        }
        return loadFull(ids.get(0), null);
    }

    @Transactional(readOnly = true)
    public PageResponse<AppointmentSummary> listAdmin(String status, UUID storeId, LocalDate from, LocalDate to,
                                                      String query, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND a.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (storeId != null) {
            where.append(" AND a.store_id = ?");
            params.add(storeId);
        }
        if (from != null) {
            where.append(" AND a.scheduled_start >= ?");
            params.add(Timestamp.from(from.atStartOfDay(STORE_ZONE).toInstant()));
        }
        if (to != null) {
            where.append(" AND a.scheduled_start < ?");
            params.add(Timestamp.from(to.plusDays(1).atStartOfDay(STORE_ZONE).toInstant()));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(COALESCE(a.selling_request_reference, '')) LIKE ? " +
                    "OR LOWER(COALESCE(a.customer_name, '')) LIKE ? " +
                    "OR COALESCE(a.customer_phone, '') LIKE ?)");
            params.add(like);
            params.add(like);
            params.add("%" + query.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM appointments a" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<AppointmentSummary> content = jdbc.query("""
                SELECT a.*, s.name AS store_name, s.city AS store_city
                FROM appointments a LEFT JOIN stores s ON s.id = a.store_id
                """ + where + " ORDER BY a.scheduled_start DESC LIMIT ? OFFSET ?",
                (rs, n) -> new AppointmentSummary(
                        rs.getObject("id", UUID.class),
                        rs.getObject("selling_request_id", UUID.class),
                        rs.getString("selling_request_reference"),
                        rs.getObject("customer_id", UUID.class),
                        rs.getString("customer_name"),
                        rs.getString("customer_phone"),
                        rs.getString("visit_type"),
                        rs.getString("status"),
                        rs.getObject("store_id", UUID.class),
                        rs.getString("store_name"),
                        rs.getString("store_city"),
                        toInstant(rs.getTimestamp("scheduled_start")),
                        toInstant(rs.getTimestamp("scheduled_end")),
                        rs.getString("city"),
                        rs.getString("pincode"),
                        rs.getInt("reschedule_count")),
                pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getAdmin(UUID id) {
        return loadFull(id, null);
    }

    @Transactional
    public AppointmentResponse rescheduleAdmin(UUID actorId, UUID id, RescheduleRequest request) {
        return rescheduleInternal(id, request, false);
    }

    @Transactional
    public AppointmentResponse updateStatusAdmin(UUID actorId, UUID id, UpdateStatusRequest request) {
        AppointmentRow row = loadRow(id);
        String target = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_APPOINTMENT_STATUS",
                    "Appointment status must be SCHEDULED, COMPLETED, CANCELLED or MISSED.");
        }
        if (target.equals(row.status())) {
            return loadFull(id, null);
        }
        Set<String> allowed = switch (row.status()) {
            case "SCHEDULED" -> Set.of("COMPLETED", "CANCELLED", "MISSED");
            default -> Set.of();
        };
        if (!allowed.contains(target)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_APPOINTMENT_TRANSITION",
                    "Appointment cannot move from " + row.status() + " to " + target + ".");
        }
        jdbc.update("UPDATE appointments SET status = ?, cancellation_reason = ?, updated_at = NOW(), updated_by = ? WHERE id = ?",
                target, target.equals("CANCELLED") ? blankToNull(request.reason()) : null, actorId, id);
        insertHistory(id, "STATUS_" + target, row.scheduledStart(), row.scheduledStart(), row.storeId(), row.storeId(),
                request.reason() == null ? "Appointment marked " + target + "." : request.reason(),
                actorId, "ADMIN");
        return loadFull(id, null);
    }

    @Transactional
    public void cancelByRequestInternal(UUID sellingRequestId, String reason, UUID actorId, String actorRole) {
        List<UUID> ids = jdbc.query("SELECT id FROM appointments WHERE selling_request_id = ? AND status = 'SCHEDULED'",
                (rs, n) -> rs.getObject("id", UUID.class), sellingRequestId);
        for (UUID id : ids) {
            AppointmentRow row = loadRow(id);
            jdbc.update("""
                    UPDATE appointments SET status = 'CANCELLED', cancellation_reason = ?, updated_by = ?,
                        updated_at = NOW() WHERE id = ?
                    """, reason, actorId, id);
            insertHistory(id, "STATUS_CANCELLED", row.scheduledStart(), row.scheduledStart(),
                    row.storeId(), row.storeId(), reason, actorId, actorRole == null ? "SYSTEM" : actorRole);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM appointments", Long.class);
        Long scheduled = jdbc.queryForObject("SELECT COUNT(*) FROM appointments WHERE status = 'SCHEDULED'", Long.class);
        Long completed = jdbc.queryForObject("SELECT COUNT(*) FROM appointments WHERE status = 'COMPLETED'", Long.class);
        Long cancelled = jdbc.queryForObject("SELECT COUNT(*) FROM appointments WHERE status = 'CANCELLED'", Long.class);
        Long stores = jdbc.queryForObject("SELECT COUNT(*) FROM stores WHERE active = TRUE", Long.class);
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("totalAppointments", total == null ? 0 : total);
        result.put("scheduledAppointments", scheduled == null ? 0 : scheduled);
        result.put("completedAppointments", completed == null ? 0 : completed);
        result.put("cancelledAppointments", cancelled == null ? 0 : cancelled);
        result.put("activeStores", stores == null ? 0 : stores);
        return result;
    }

    @Transactional
    public AppointmentResponse rescheduleInternal(UUID id, RescheduleRequest request, boolean calledFromAcquisition) {
        AppointmentRow row = loadRow(id);
        if (!"SCHEDULED".equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_NOT_RESCHEDULABLE",
                    "Only scheduled appointments can be rescheduled.");
        }
        Instant start = request.scheduledStart();
        if (start == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "New start time is required.");
        }
        UUID targetStoreId = row.visitType().equals("STORE_VISIT")
                ? (request.storeId() != null ? requireStore(request.storeId()) : row.storeId())
                : null;
        String address1 = request.addressLine1() != null ? blankToNull(request.addressLine1()) : row.addressLine1();
        String address2 = request.addressLine2() != null ? blankToNull(request.addressLine2()) : row.addressLine2();
        String city = request.city() != null ? blankToNull(request.city()) : row.city();
        String state = request.state() != null ? blankToNull(request.state()) : row.state();
        String pincode = request.pincode() != null ? blankToNull(request.pincode()) : row.pincode();
        if (row.visitType().equals("STORE_VISIT") && targetStoreId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "A store is required for store visits.");
        }
        if (row.visitType().equals("HOME_VISIT")) {
            require(address1, "Home visit address is required.");
            require(city, "City is required for home visits.");
            require(state, "State is required for home visits.");
            require(pincode, "Pincode is required for home visits.");
        }
        Instant end = request.scheduledEnd() != null ? request.scheduledEnd()
                : start.plusSeconds(defaultDurationMinutes(targetStoreId) * 60L);
        validateTimes(start, end);
        validateSlotAvailability(row.visitType(), targetStoreId, row.customerId(), pincode, start, end, id);
        jdbc.update("""
                UPDATE appointments SET store_id = ?, scheduled_start = ?, scheduled_end = ?,
                    address_line1 = ?, address_line2 = ?, city = ?, state = ?, pincode = ?,
                    notes = COALESCE(?, notes), reschedule_count = reschedule_count + 1,
                    customer_name = COALESCE(?, customer_name), customer_phone = COALESCE(?, customer_phone),
                    selling_request_reference = COALESCE(?, selling_request_reference),
                    updated_at = NOW(), updated_by = ?
                WHERE id = ?
                """,
                targetStoreId, Timestamp.from(start), Timestamp.from(end), address1, address2,
                city, state, pincode, blankToNull(request.notes()),
                blankToNull(request.customerName()), blankToNull(request.customerPhone()),
                blankToNull(request.sellingRequestReference()), request.actorId(), id);
        insertHistory(id, "RESCHEDULED", row.scheduledStart(), start, row.storeId(), targetStoreId,
                request.reason() == null ? "Visit rescheduled." : request.reason(),
                request.actorId(), request.actorRole() == null ? "ADMIN" : request.actorRole());
        return loadFull(id, null);
    }

    private void validateTimes(Instant start, Instant end) {
        if (end == null || !end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIT_TIME", "Visit end must be after start.");
        }
        long minutes = (end.getEpochSecond() - start.getEpochSecond()) / 60;
        if (minutes < 15 || minutes > 480) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIT_DURATION",
                    "Visit duration must be between 15 minutes and 8 hours.");
        }
    }

    private void validateSlotAvailability(String visitType, UUID storeId, UUID customerId, String pincode,
                                         Instant start, Instant end, UUID excludeAppointmentId) {
        if ("STORE_VISIT".equals(visitType)) {
            StoreService.StoreResponse store = storeService.get(storeId);
            if (!store.active()) {
                throw new ApiException(HttpStatus.CONFLICT, "STORE_UNAVAILABLE", "Selected store is not available.");
            }
            ZonedDateTime zoned = start.atZone(STORE_ZONE);
            LocalDate date = zoned.toLocalDate();
            LocalTime time = zoned.toLocalTime();
            if (!workingDay(store.workingDays(), date.getDayOfWeek())) {
                throw new ApiException(HttpStatus.CONFLICT, "STORE_CLOSED",
                        "The selected store is closed on this day.");
            }
            if (time.isBefore(store.openTime()) || !end.atZone(STORE_ZONE).toLocalTime().isAfter(time)
                    || time.plusMinutes(store.slotDurationMinutes()).isAfter(store.closeTime())) {
                throw new ApiException(HttpStatus.CONFLICT, "OUTSIDE_STORE_HOURS",
                        "Selected time is outside the store's working hours.");
            }
            String sql = """
                    SELECT COUNT(*) FROM appointments
                    WHERE store_id = ? AND status = 'SCHEDULED'
                      AND scheduled_start < ? AND scheduled_end > ?
                    """ + (excludeAppointmentId == null ? "" : " AND id <> ?");
            Long count = excludeAppointmentId == null
                    ? jdbc.queryForObject(sql, Long.class, storeId, Timestamp.from(end), Timestamp.from(start))
                    : jdbc.queryForObject(sql, Long.class, storeId, Timestamp.from(end), Timestamp.from(start), excludeAppointmentId);
            if (count != null && count >= store.maxBookingsPerSlot()) {
                throw new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "The selected store slot is fully booked. Please choose another time.");
            }
        } else {
            String sql = """
                    SELECT COUNT(*) FROM appointments
                    WHERE visit_type = 'HOME_VISIT' AND status = 'SCHEDULED'
                      AND LOWER(COALESCE(pincode, '')) = LOWER(?)
                      AND scheduled_start < ? AND scheduled_end > ?
                    """ + (excludeAppointmentId == null ? "" : " AND id <> ?");
            Long count = excludeAppointmentId == null
                    ? jdbc.queryForObject(sql, Long.class, pincode == null ? "" : pincode, Timestamp.from(end), Timestamp.from(start))
                    : jdbc.queryForObject(sql, Long.class, pincode == null ? "" : pincode, Timestamp.from(end),
                    Timestamp.from(start), excludeAppointmentId);
            if (count != null && count >= 1) {
                throw new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "A home visit is already scheduled in this area at the selected time. Please choose another slot.");
            }
        }
        String customerSql = """
                SELECT COUNT(*) FROM appointments
                WHERE customer_id = ? AND status = 'SCHEDULED'
                  AND scheduled_start < ? AND scheduled_end > ?
                """ + (excludeAppointmentId == null ? "" : " AND id <> ?");
        Long customerConflicts = excludeAppointmentId == null
                ? jdbc.queryForObject(customerSql, Long.class, customerId, Timestamp.from(end), Timestamp.from(start))
                : jdbc.queryForObject(customerSql, Long.class, customerId, Timestamp.from(end),
                Timestamp.from(start), excludeAppointmentId);
        if (customerConflicts != null && customerConflicts > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CUSTOMER_APPOINTMENT_CONFLICT",
                    "You already have another visit scheduled at this time.");
        }
    }

    private AppointmentResponse loadFull(UUID id, UUID customerFilter) {
        AppointmentRow row = loadRow(id);
        if (customerFilter != null && !row.customerId().equals(customerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found.");
        }
        List<Map<String, Object>> raw = jdbc.queryForList("""
                SELECT a.*, s.name AS store_name, s.city AS store_city, s.address_line1 AS store_address,
                       s.phone AS store_phone
                FROM appointments a LEFT JOIN stores s ON s.id = a.store_id WHERE a.id = ?
                """, id);
        Map<String, Object> r = raw.get(0);
        List<HistoryResponse> history = jdbc.query("""
                SELECT * FROM appointment_history WHERE appointment_id = ? ORDER BY occurred_at ASC
                """, (rs, n) -> new HistoryResponse(
                rs.getObject("id", UUID.class), rs.getString("event"),
                toInstant(rs.getTimestamp("previous_start")), toInstant(rs.getTimestamp("new_start")),
                rs.getObject("previous_store_id", UUID.class), rs.getObject("new_store_id", UUID.class),
                rs.getString("reason"), rs.getObject("actor_id", UUID.class), rs.getString("actor_role"),
                toInstant(rs.getTimestamp("occurred_at"))), id);
        return new AppointmentResponse(
                row.id(), row.sellingRequestId(), row.sellingRequestReference(),
                row.customerId(), (String) r.get("customer_name"), (String) r.get("customer_phone"),
                row.storeId(), (String) r.get("store_name"), (String) r.get("store_city"),
                (String) r.get("store_address"), (String) r.get("store_phone"),
                row.visitType(), row.status(),
                toInstant((Timestamp) r.get("scheduled_start")), toInstant((Timestamp) r.get("scheduled_end")),
                (String) r.get("address_line1"), (String) r.get("address_line2"),
                (String) r.get("city"), (String) r.get("state"), (String) r.get("pincode"),
                (String) r.get("notes"), (Integer) r.get("reschedule_count"),
                (String) r.get("cancellation_reason"),
                toInstant((Timestamp) r.get("created_at")), toInstant((Timestamp) r.get("updated_at")),
                history
        );
    }

    private AppointmentRow loadRow(UUID id) {
        List<AppointmentRow> rows = jdbc.query("SELECT * FROM appointments WHERE id = ?",
                (rs, n) -> new AppointmentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("selling_request_id", UUID.class),
                        rs.getString("selling_request_reference"),
                        rs.getObject("customer_id", UUID.class),
                        rs.getObject("store_id", UUID.class),
                        rs.getString("visit_type"),
                        rs.getString("status"),
                        toInstant(rs.getTimestamp("scheduled_start")),
                        toInstant(rs.getTimestamp("scheduled_end")),
                        rs.getString("address_line1"),
                        rs.getString("address_line2"),
                        rs.getString("city"),
                        rs.getString("state"),
                        rs.getString("pincode")), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment was not found.");
        }
        return rows.get(0);
    }

    private UUID requireStore(UUID storeId) {
        if (storeId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Store is required.");
        }
        storeService.get(storeId);
        return storeId;
    }

    private int defaultDurationMinutes(UUID storeId) {
        if (storeId == null) {
            return 60;
        }
        try {
            return storeService.get(storeId).slotDurationMinutes();
        } catch (RuntimeException ex) {
            return 60;
        }
    }

    private String normalizeVisitType(String visitType) {
        String normalized = visitType == null ? "" : visitType.trim().toUpperCase(Locale.ROOT);
        if (!VISIT_TYPES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIT_TYPE",
                    "Visit type must be HOME_VISIT or STORE_VISIT.");
        }
        return normalized;
    }

    private boolean workingDay(String workingDays, DayOfWeek day) {
        String shortCode = switch (day) {
            case MONDAY -> "MON";
            case TUESDAY -> "TUE";
            case WEDNESDAY -> "WED";
            case THURSDAY -> "THU";
            case FRIDAY -> "FRI";
            case SATURDAY -> "SAT";
            case SUNDAY -> "SUN";
        };
        return workingDays == null || Set.of(workingDays.toUpperCase(Locale.ROOT).split(",")).contains(shortCode);
    }

    private void insertHistory(UUID appointmentId, String event, Instant previousStart, Instant newStart,
                               UUID previousStoreId, UUID newStoreId, String reason, UUID actorId, String actorRole) {
        jdbc.update("""
                INSERT INTO appointment_history (id, appointment_id, event, previous_start, new_start,
                    previous_store_id, new_store_id, reason, actor_id, actor_role, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), appointmentId, event,
                previousStart == null ? null : Timestamp.from(previousStart),
                newStart == null ? null : Timestamp.from(newStart),
                previousStoreId, newStoreId, reason, actorId, actorRole);
    }

    private void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record AppointmentRow(UUID id, UUID sellingRequestId, String sellingRequestReference, UUID customerId,
                                  UUID storeId, String visitType, String status, Instant scheduledStart,
                                  Instant scheduledEnd, String addressLine1, String addressLine2,
                                  String city, String state, String pincode) {
    }

    public record UpsertAppointmentRequest(UUID sellingRequestId, String sellingRequestReference,
                                           UUID customerId, String customerName, String customerPhone,
                                           String visitType, Instant scheduledStart, Instant scheduledEnd,
                                           UUID storeId, String addressLine1, String addressLine2,
                                           String city, String state, String pincode, String notes,
                                           String reason, UUID actorId, String actorRole) {
    }

    public record RescheduleRequest(Instant scheduledStart, Instant scheduledEnd, UUID storeId,
                                    String addressLine1, String addressLine2, String city, String state,
                                    String pincode, String notes, String reason, UUID actorId,
                                    String actorRole, String customerName, String customerPhone,
                                    String sellingRequestReference) {
    }

    public record UpdateStatusRequest(String status, String reason) {
    }

    public record HistoryResponse(UUID id, String event, Instant previousStart, Instant newStart,
                                  UUID previousStoreId, UUID newStoreId, String reason,
                                  UUID actorId, String actorRole, Instant occurredAt) {
    }

    public record AppointmentResponse(UUID id, UUID sellingRequestId, String sellingRequestReference,
                                      UUID customerId, String customerName, String customerPhone,
                                      UUID storeId, String storeName, String storeCity, String storeAddress,
                                      String storePhone, String visitType, String status,
                                      Instant scheduledStart, Instant scheduledEnd,
                                      String addressLine1, String addressLine2, String city, String state,
                                      String pincode, String notes, int rescheduleCount,
                                      String cancellationReason, Instant createdAt, Instant updatedAt,
                                      List<HistoryResponse> history) {
    }

    public record AppointmentSummary(UUID id, UUID sellingRequestId, String sellingRequestReference,
                                     UUID customerId, String customerName, String customerPhone,
                                     String visitType, String status, UUID storeId, String storeName,
                                     String storeCity, Instant scheduledStart, Instant scheduledEnd,
                                     String city, String pincode, int rescheduleCount) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
