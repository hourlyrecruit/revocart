package com.revocart.operations.service;

import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.client.NotificationInternalClient;
import com.revocart.operations.client.PaymentInternalClient;
import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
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
public class SellingRequestService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> ACTIVE_UPLOAD_STATUSES = Set.of(
            AcquisitionStatus.SUBMITTED, AcquisitionStatus.UNDER_REVIEW, AcquisitionStatus.CONTACT_PENDING,
            AcquisitionStatus.CONTACTED, AcquisitionStatus.VISIT_SCHEDULED, AcquisitionStatus.INSPECTION_IN_PROGRESS,
            AcquisitionStatus.INSPECTION_COMPLETED, AcquisitionStatus.OFFER_MADE,
            AcquisitionStatus.CUSTOMER_ACCEPTED, AcquisitionStatus.DEVICE_COLLECTED,
            AcquisitionStatus.PAYMENT_PENDING, AcquisitionStatus.PAYMENT_FAILED);

    private final JdbcTemplate jdbc;
    private final AppointmentService appointmentService;
    private final PaymentInternalClient paymentClient;
    private final NotificationInternalClient notificationClient;
    private final InventoryInternalClient inventoryClient;
    private final AcquisitionUploadService uploadService;
    private final ObjectMapper objectMapper;

    public SellingRequestService(JdbcTemplate jdbc,
                                 AppointmentService appointmentService,
                                 PaymentInternalClient paymentClient,
                                 NotificationInternalClient notificationClient,
                                 InventoryInternalClient inventoryClient,
                                 AcquisitionUploadService uploadService,
                                 ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.appointmentService = appointmentService;
        this.paymentClient = paymentClient;
        this.notificationClient = notificationClient;
        this.inventoryClient = inventoryClient;
        this.uploadService = uploadService;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ Customer APIs

    @Transactional
    public CustomerDetail create(UUID customerId, CreateSellingRequest request) {
        validateCreate(request);
        String visitType = request.visitType().trim().toUpperCase(Locale.ROOT);
        Instant start = request.preferredStart();
        Instant end = request.preferredEnd() != null ? request.preferredEnd() : start.plusSeconds(3600);
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Visit end time must be after the visit start time.");
        }
        if (start.isBefore(Instant.now().minusSeconds(300))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VISIT_TIME_IN_PAST",
                    "Preferred visit time must be in the future.");
        }
        if ("STORE_VISIT".equals(visitType) && request.preferredStoreId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Please select a store for a store visit.");
        }
        if ("HOME_VISIT".equals(visitType)) {
            require(request.addressLine1(), "Address line 1 is required for a home visit.");
            require(request.city(), "City is required for a home visit.");
            require(request.state(), "State is required for a home visit.");
            require(request.pincode(), "Pincode is required for a home visit.");
        }
        UUID id = UUID.randomUUID();
        String reference = reference("RC-SELL");
        String checklistJson = toJson(request.conditionChecklist() == null ? Map.of() : request.conditionChecklist(), "{}");
        String accessoriesJson = toJson(request.accessories() == null ? List.of() : request.accessories(), "[]");
        String notes = blankToNull(request.customerNotes());
        String visibleMessage = "Your selling request " + reference + " has been submitted. Our team will review it shortly.";

        jdbc.update("""
                INSERT INTO selling_requests (id, request_reference, customer_id, status,
                    device_category, brand, model, variant, storage, purchase_year, imei_serial,
                    condition_checklist, accessories, customer_notes, visit_type, preferred_store_id,
                    preferred_date, preferred_start, preferred_end, address_line1, address_line2,
                    city, state, pincode, customer_name, customer_phone, customer_email,
                    customer_visible_message, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """,
                id, reference, customerId, AcquisitionStatus.SUBMITTED,
                request.deviceCategory().trim().toUpperCase(Locale.ROOT), request.brand().trim(),
                request.model().trim(), blankToNull(request.variant()), blankToNull(request.storage()),
                request.purchaseYear(), blankToNull(request.imeiSerial()), checklistJson, accessoriesJson, notes,
                visitType, request.preferredStoreId(),
                start.atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate(),
                Timestamp.from(start), Timestamp.from(end),
                blankToNull(request.addressLine1()), blankToNull(request.addressLine2()),
                blankToNull(request.city()), blankToNull(request.state()), blankToNull(request.pincode()),
                request.customerName().trim(), request.customerPhone().trim(), blankToNull(request.customerEmail()),
                visibleMessage);
        insertHistory(id, null, AcquisitionStatus.SUBMITTED, visibleMessage,
                "Selling request created by customer.", customerId, "BUYER");
        insertAudit(id, "REQUEST_CREATED", customerId, "BUYER", "Reference " + reference);

        appointmentService.upsertInternal(new AppointmentService.UpsertAppointmentRequest(
                id, reference, customerId, request.customerName().trim(), request.customerPhone().trim(),
                visitType, start, end, request.preferredStoreId(),
                blankToNull(request.addressLine1()), blankToNull(request.addressLine2()),
                blankToNull(request.city()), blankToNull(request.state()), blankToNull(request.pincode()),
                notes, "Visit requested by customer.", customerId, "BUYER"));

        notificationClient.notifyUser(customerId, "SELLING_REQUEST_SUBMITTED", "Selling request submitted",
                "Your selling request " + reference + " has been received.", "SELLING_REQUEST", id);
        return getOwn(customerId, id);
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerSummary> listOwn(UUID customerId, String status, String query, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE r.customer_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(customerId);
        appendCommonFilters(where, params, status, query, null);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM selling_requests r" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<CustomerSummary> content = jdbc.query("""
                SELECT r.*, (SELECT COUNT(*) FROM selling_request_attachments a WHERE a.request_id = r.id) AS attachment_count
                FROM selling_requests r
                """ + where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> new CustomerSummary(
                        rs.getObject("id", UUID.class), rs.getString("request_reference"),
                        rs.getString("status"), rs.getString("device_category"), rs.getString("brand"),
                        rs.getString("model"), rs.getString("variant"), rs.getString("visit_type"),
                        toInstant(rs.getTimestamp("preferred_start")), rs.getBigDecimal("offer_amount"),
                        rs.getString("offer_currency"), rs.getString("customer_decision"),
                        rs.getInt("attachment_count"),
                        toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at"))),
                pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    @Transactional(readOnly = true)
    public CustomerDetail getOwn(UUID customerId, UUID id) {
        RequestRow row = loadRow(id);
        if (!row.customerId().equals(customerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        return buildCustomerDetail(row);
    }

    @Transactional
    public CustomerDetail acceptOffer(UUID customerId, UUID id, DecisionRequest request) {
        return decideOffer(customerId, id, true, request);
    }

    @Transactional
    public CustomerDetail declineOffer(UUID customerId, UUID id, DecisionRequest request) {
        return decideOffer(customerId, id, false, request);
    }

    private CustomerDetail decideOffer(UUID customerId, UUID id, boolean accept, DecisionRequest request) {
        RequestRow row = loadRow(id);
        if (!row.customerId().equals(customerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        if (row.customerDecision() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_ALREADY_DECIDED",
                    "You have already responded to this offer. A decision can only be made once.");
        }
        if (!AcquisitionStatus.OFFER_MADE.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_NOT_AVAILABLE",
                    "There is no active offer awaiting your response.");
        }
        String target = accept ? AcquisitionStatus.CUSTOMER_ACCEPTED : AcquisitionStatus.OFFER_DECLINED;
        String decision = accept ? "ACCEPTED" : "DECLINED";
        String note = request == null ? null : blankToNull(request.note());
        String amountText = row.offerAmount() == null ? "" : " of INR " + row.offerAmount().setScale(2, RoundingMode.HALF_UP);
        String description = accept
                ? "You accepted the offer" + amountText + ". RevoCart will arrange device collection."
                : "You declined the offer" + amountText + ". This selling request is now closed.";
        int updated = jdbc.update("""
                UPDATE selling_requests SET status = ?, customer_decision = ?, customer_decision_at = NOW(),
                    customer_decision_note = ?, customer_visible_message = ?, updated_at = NOW()
                WHERE id = ? AND status = ? AND customer_decision IS NULL
                """, target, decision, note, description, id, AcquisitionStatus.OFFER_MADE);
        if (updated == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_ALREADY_DECIDED", "Offer decision was already recorded.");
        }
        insertHistory(id, AcquisitionStatus.OFFER_MADE, target, description,
                "Customer " + decision.toLowerCase(Locale.ROOT) + " offer." + (note == null ? "" : " Customer note: " + note),
                customerId, "BUYER");
        insertAudit(id, accept ? "OFFER_ACCEPTED" : "OFFER_DECLINED", customerId, "BUYER",
                "Decision=" + decision + (note == null ? "" : ", note=" + note));
        notificationClient.notifyUser(customerId, accept ? "SELLING_OFFER_ACCEPTED" : "SELLING_OFFER_DECLINED",
                accept ? "Offer accepted" : "Offer declined", description, "SELLING_REQUEST", id);
        return buildCustomerDetail(loadRow(id));
    }

    @Transactional
    public CustomerDetail cancelOwn(UUID customerId, UUID id, CancelRequest request) {
        RequestRow row = loadRow(id);
        if (!row.customerId().equals(customerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        if (!AcquisitionStatus.canCustomerCancel(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "This selling request can no longer be cancelled online.");
        }
        String reason = request == null ? null : blankToNull(request.reason());
        String description = "You cancelled this selling request." + (reason == null ? "" : " Reason: " + reason);
        jdbc.update("""
                UPDATE selling_requests SET status = ?, cancellation_reason = ?,
                    customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """, AcquisitionStatus.CUSTOMER_CANCELLED, reason, description, id);
        insertHistory(id, row.status(), AcquisitionStatus.CUSTOMER_CANCELLED, description,
                "Customer cancelled request." + (reason == null ? "" : " Reason: " + reason),
                customerId, "BUYER");
        insertAudit(id, "REQUEST_CANCELLED_BY_CUSTOMER", customerId, "BUYER", reason);
        try {
            appointmentService.cancelByRequestInternal(id,
                    reason == null ? "Selling request cancelled by customer." : reason, customerId, "BUYER");
        } catch (RuntimeException ignored) {
            // Appointment cancellation is best-effort; the request itself is already cancelled.
        }
        notificationClient.notifyUser(customerId, "SELLING_REQUEST_CANCELLED", "Selling request cancelled",
                description, "SELLING_REQUEST", id);
        return buildCustomerDetail(loadRow(id));
    }

    @Transactional
    public AttachmentResponse uploadAttachment(UUID userId, String role, UUID id, MultipartFile file, String attachmentType) {
        RequestRow row = loadRow(id);
        if ("BUYER".equals(role) && !row.customerId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        if ("BUYER".equals(role) && !ACTIVE_UPLOAD_STATUSES.contains(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ATTACHMENT_NOT_ALLOWED",
                    "Files can no longer be added to this selling request.");
        }
        String type = attachmentType == null || attachmentType.isBlank()
                ? "IMAGE" : attachmentType.trim().toUpperCase(Locale.ROOT);
        if (!"IMAGE".equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ATTACHMENT_TYPE",
                    "Acquisition submissions accept product photos only; documents and identity files are not accepted.");
        }
        AcquisitionUploadService.StoredFile stored = uploadService.store(file);
        UUID attachmentId = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO selling_request_attachments (id, request_id, uploaded_by, uploaded_by_role,
                        attachment_type, original_filename, content_type, size_bytes, storage_key, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                    """, attachmentId, id, userId, role, type, stored.originalFilename(), stored.contentType(),
                    stored.sizeBytes(), stored.storageKey());
        } catch (RuntimeException ex) {
            uploadService.deleteQuietly(stored.storageKey());
            throw ex;
        }
        insertAudit(id, "ATTACHMENT_UPLOADED", userId, role,
                "Attachment " + attachmentId + " (" + stored.originalFilename() + ", " + stored.sizeBytes() + " bytes)");
        return new AttachmentResponse(attachmentId, type, stored.originalFilename(), stored.contentType(),
                stored.sizeBytes(), toInstantNow(), "/api/v1/selling-requests/" + id + "/attachments/" + attachmentId + "/download");
    }

    @Transactional(readOnly = true)
    public AttachmentDownload downloadAttachment(UUID userId, boolean admin, UUID id, UUID attachmentId) {
        RequestRow row = loadRow(id);
        if (!admin && !row.customerId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        List<AttachmentDownload> rows = jdbc.query("""
                SELECT * FROM selling_request_attachments WHERE id = ? AND request_id = ?
                """, (rs, n) -> new AttachmentDownload(
                uploadService.load(rs.getString("storage_key")),
                rs.getString("original_filename"), rs.getString("content_type")), attachmentId, id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTACHMENT_NOT_FOUND", "Attachment was not found.");
        }
        return rows.get(0);
    }

    // ------------------------------------------------------------------ Admin APIs

    @Transactional(readOnly = true)
    public PageResponse<AdminSummary> listAdmin(String status, String visitType, String query,
                                                LocalDate from, LocalDate to, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        appendCommonFilters(where, params, status, query, null);
        if (visitType != null && !visitType.isBlank()) {
            where.append(" AND r.visit_type = ?");
            params.add(visitType.trim().toUpperCase(Locale.ROOT));
        }
        if (from != null) {
            where.append(" AND r.created_at >= ?");
            params.add(Timestamp.from(from.atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant()));
        }
        if (to != null) {
            where.append(" AND r.created_at < ?");
            params.add(Timestamp.from(to.plusDays(1).atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant()));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM selling_requests r" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<AdminSummary> content = jdbc.query("""
                SELECT r.*, (SELECT COUNT(*) FROM selling_request_attachments a WHERE a.request_id = r.id) AS attachment_count
                FROM selling_requests r
                """ + where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> new AdminSummary(
                        rs.getObject("id", UUID.class), rs.getString("request_reference"),
                        rs.getObject("customer_id", UUID.class), rs.getString("customer_name"),
                        rs.getString("customer_phone"), rs.getString("status"),
                        rs.getString("device_category"), rs.getString("brand"), rs.getString("model"),
                        rs.getString("visit_type"), toInstant(rs.getTimestamp("preferred_start")),
                        rs.getBigDecimal("offer_amount"), rs.getString("offer_currency"),
                        rs.getString("customer_decision"), rs.getInt("attachment_count"),
                        toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at"))),
                pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    @Transactional(readOnly = true)
    public AdminDetail getAdmin(UUID id) {
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail updateStatusAdmin(UUID actorId, UUID id, StatusUpdateRequest request) {
        RequestRow row = loadRow(id);
        String target = normalizeStatus(request == null ? null : request.status());
        if (!AcquisitionStatus.GENERIC_ADMIN_TARGETS.contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEDICATED_ACTION_REQUIRED",
                    "This status must be reached through its dedicated workflow action.");
        }
        if (target.equals(row.status())) {
            return buildAdminDetail(row);
        }
        if (!AcquisitionStatus.canTransition(row.status(), target)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Cannot move selling request from " + row.status() + " to " + target + ".");
        }
        String visible = firstNonBlank(request.customerVisibleMessage(), request.note(),
                AcquisitionStatus.defaultDescription(target));
        String internal = firstNonBlank(request.internalNote(), request.note());
        if (AcquisitionStatus.REJECTED.equals(target)) {
            visible = firstNonBlank(request.customerVisibleMessage(), "This selling request was not approved"
                    + (request.note() == null ? "." : ": " + request.note()));
            jdbc.update("UPDATE selling_requests SET rejection_reason = ? WHERE id = ?", request.note(), id);
        }
        if (AcquisitionStatus.CUSTOMER_CANCELLED.equals(target)) {
            jdbc.update("UPDATE selling_requests SET cancellation_reason = COALESCE(?, cancellation_reason) WHERE id = ?",
                    request.note(), id);
        }
        jdbc.update("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW()
                WHERE id = ?
                """, target, visible, id);
        insertHistory(id, row.status(), target, visible, internal, actorId, "ADMIN");
        insertAudit(id, "STATUS_CHANGED", actorId, "ADMIN", row.status() + " -> " + target + (internal == null ? "" : " | " + internal));
        notificationClient.notifyUser(row.customerId(), "SELLING_" + target, "Selling request updated",
                visible, "SELLING_REQUEST", id);
        if (AcquisitionStatus.CUSTOMER_CANCELLED.equals(target) || AcquisitionStatus.REJECTED.equals(target)
                || AcquisitionStatus.CUSTOMER_UNAVAILABLE.equals(target)) {
            try {
                appointmentService.cancelByRequestInternal(id, visible, actorId, "ADMIN");
            } catch (RuntimeException ignored) {
                // Best-effort appointment cleanup.
            }
        }
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail createInventoryIntakeAdmin(UUID actorId, UUID id) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.COMPLETED.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Inventory entry is allowed only after the acquisition is COMPLETED.");
        }
        Long existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM selling_request_audit_logs
                WHERE request_id = ? AND action = 'INVENTORY_INTAKE_CREATED'
                """, Long.class, id);
        if (existing != null && existing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INVENTORY_INTAKE_ALREADY_CREATED",
                    "Inventory entry was already recorded for this acquisition.");
        }
        intakeAcquiredDevice(row);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public Map<String, Object> recordCorrectionAdmin(UUID actorId, UUID id, Map<String, Object> body) {
        loadRow(id);
        String field = body == null || body.get("fieldName") == null ? null : String.valueOf(body.get("fieldName")).trim();
        String value = body == null || body.get("correctedValue") == null ? null : String.valueOf(body.get("correctedValue")).trim();
        String reason = body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason")).trim();
        if (field == null || field.isEmpty() || value == null || value.isEmpty() || reason == null || reason.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Correction field name, corrected value and reason are required.");
        }
        UUID correctionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO acquisition_corrections (id, selling_request_id, field_name, corrected_value, reason, recorded_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, correctionId, id, field, value, reason, actorId);
        insertAudit(id, "CORRECTION_RECORDED", actorId, "ADMIN", field + " = " + value + " | Reason: " + reason);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", correctionId);
        result.put("sellingRequestId", id);
        result.put("fieldName", field);
        result.put("correctedValue", value);
        result.put("reason", reason);
        result.put("recordedBy", actorId);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCorrectionsAdmin(UUID id) {
        loadRow(id);
        return jdbc.queryForList("""
                SELECT id, selling_request_id, field_name, corrected_value, reason, recorded_by, created_at
                FROM acquisition_corrections WHERE selling_request_id = ? ORDER BY created_at ASC
                """, id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> reportRows(LocalDate from, LocalDate to, String status) {
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.request_reference, r.status, r.visit_type, r.device_category, r.brand, r.model,
                       r.customer_name, r.customer_phone, r.offer_amount, r.offer_currency, r.customer_decision,
                       r.inspection_result, r.collection_receipt, r.created_at, r.updated_at
                FROM selling_requests r WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();
        if (from != null) {
            sql.append(" AND r.created_at >= ?");
            params.add(Timestamp.from(from.atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant()));
        }
        if (to != null) {
            sql.append(" AND r.created_at < ?");
            params.add(Timestamp.from(to.plusDays(1).atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant()));
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND r.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY r.created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public AdminDetail updateNotesAdmin(UUID actorId, UUID id, NotesRequest request) {
        RequestRow row = loadRow(id);
        String internal = request == null ? null : blankToNull(request.internalNotes());
        String visible = request == null ? null : blankToNull(request.customerVisibleMessage());
        if (internal != null) {
            jdbc.update("UPDATE selling_requests SET internal_notes = ?, updated_at = NOW() WHERE id = ?", internal, id);
            insertAudit(id, "INTERNAL_NOTE_UPDATED", actorId, "ADMIN", internal);
        }
        if (visible != null) {
            jdbc.update("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?", visible, id);
            jdbc.update("""
                    INSERT INTO selling_request_messages (id, request_id, author_id, author_role, visibility, message, created_at)
                    VALUES (?, ?, ?, 'ADMIN', 'CUSTOMER', ?, NOW())
                    """, UUID.randomUUID(), id, actorId, visible);
            insertAudit(id, "CUSTOMER_MESSAGE_SENT", actorId, "ADMIN", visible);
            notificationClient.notifyUser(row.customerId(), "SELLING_MESSAGE", "Update on " + row.requestReference(),
                    visible, "SELLING_REQUEST", id);
        }
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail addMessageAdmin(UUID actorId, UUID id, MessageRequest request) {
        RequestRow row = loadRow(id);
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Message is required.");
        }
        String visibility = request.visibility() == null || request.visibility().isBlank()
                ? "CUSTOMER" : request.visibility().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CUSTOMER", "INTERNAL").contains(visibility)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIBILITY",
                    "Visibility must be CUSTOMER or INTERNAL.");
        }
        String message = request.message().trim();
        jdbc.update("""
                INSERT INTO selling_request_messages (id, request_id, author_id, author_role, visibility, message, created_at)
                VALUES (?, ?, ?, 'ADMIN', ?, ?, NOW())
                """, UUID.randomUUID(), id, actorId, visibility, message);
        if ("CUSTOMER".equals(visibility)) {
            jdbc.update("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?",
                    message, id);
            notificationClient.notifyUser(row.customerId(), "SELLING_MESSAGE", "Update on " + row.requestReference(),
                    message, "SELLING_REQUEST", id);
        } else {
            jdbc.update("UPDATE selling_requests SET updated_at = NOW() WHERE id = ?", id);
        }
        insertAudit(id, "MESSAGE_ADDED", actorId, "ADMIN", visibility + ": " + message);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail scheduleAdmin(UUID actorId, UUID id, ScheduleRequest request) {
        RequestRow row = loadRow(id);
        if (!Set.of(AcquisitionStatus.CONTACTED, AcquisitionStatus.VISIT_SCHEDULED).contains(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "The visit can only be scheduled after the customer has been contacted.");
        }
        if (request == null || request.scheduledStart() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Scheduled start time is required.");
        }
        Instant start = request.scheduledStart();
        Instant end = request.scheduledEnd() != null ? request.scheduledEnd() : start.plusSeconds(3600);
        boolean wasScheduled = AcquisitionStatus.VISIT_SCHEDULED.equals(row.status());
        UUID storeId = row.visitType().equals("STORE_VISIT")
                ? (request.storeId() != null ? request.storeId() : row.preferredStoreId()) : null;
        appointmentService.upsertInternal(new AppointmentService.UpsertAppointmentRequest(
                id, row.requestReference(), row.customerId(), row.customerName(), row.customerPhone(),
                row.visitType(), start, end, storeId, row.addressLine1(), row.addressLine2(),
                row.city(), row.state(), row.pincode(), request.notes(),
                wasScheduled ? "Visit rescheduled by RevoCart." : "Visit confirmed by RevoCart.",
                actorId, "ADMIN"));

        if (!wasScheduled) {
            String description = "Your device visit has been confirmed for " + start + ".";
            jdbc.update("""
                    UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                    """, AcquisitionStatus.VISIT_SCHEDULED, description, id);
            insertHistory(id, row.status(), AcquisitionStatus.VISIT_SCHEDULED, description,
                    request.notes(), actorId, "ADMIN");
            insertAudit(id, "VISIT_SCHEDULED", actorId, "ADMIN", "Start=" + start);
            notificationClient.notifyUser(row.customerId(), "SELLING_VISIT_SCHEDULED", "Visit scheduled",
                    description, "SELLING_REQUEST", id);
        } else {
            String description = "Your device visit has been rescheduled to " + start + ".";
            jdbc.update("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?",
                    description, id);
            insertHistory(id, AcquisitionStatus.VISIT_SCHEDULED, AcquisitionStatus.VISIT_SCHEDULED,
                    description, request.notes(), actorId, "ADMIN");
            insertAudit(id, "VISIT_RESCHEDULED_BY_ADMIN", actorId, "ADMIN",
                    "NewStart=" + start + (request.notes() == null ? "" : " | " + request.notes()));
            notificationClient.notifyUser(row.customerId(), "SELLING_VISIT_RESCHEDULED", "Visit rescheduled",
                    description, "SELLING_REQUEST", id);
        }
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail startInspectionAdmin(UUID actorId, UUID id, StartInspectionRequest request) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.VISIT_SCHEDULED.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Inspection can only start when a visit is scheduled.");
        }
        String visible = AcquisitionStatus.defaultDescription(AcquisitionStatus.INSPECTION_IN_PROGRESS);
        jdbc.update("""
                UPDATE selling_requests SET status = ?, inspection_started_at = NOW(),
                    inspected_by = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """, AcquisitionStatus.INSPECTION_IN_PROGRESS, actorId, visible, id);
        insertHistory(id, row.status(), AcquisitionStatus.INSPECTION_IN_PROGRESS, visible,
                request == null ? null : blankToNull(request.notes()), actorId, "ADMIN");
        insertAudit(id, "INSPECTION_STARTED", actorId, "ADMIN", request == null ? null : request.notes());
        notificationClient.notifyUser(row.customerId(), "SELLING_INSPECTION_STARTED", "Inspection started",
                visible, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail completeInspectionAdmin(UUID actorId, UUID id, CompleteInspectionRequest request) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.INSPECTION_IN_PROGRESS.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Inspection can only be completed while it is in progress.");
        }
        String result = request == null || request.result() == null ? "PASSED"
                : request.result().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PASSED", "FAILED").contains(result)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INSPECTION_RESULT",
                    "Inspection result must be PASSED or FAILED.");
        }
        String target = "FAILED".equals(result)
                ? AcquisitionStatus.INSPECTION_FAILED : AcquisitionStatus.INSPECTION_COMPLETED;
        String visible = request != null && request.customerVisibleMessage() != null && !request.customerVisibleMessage().isBlank()
                ? request.customerVisibleMessage().trim()
                : ("FAILED".equals(result)
                ? "The device did not pass inspection." + (request != null && request.findings() != null
                ? " " + request.findings() : "")
                : AcquisitionStatus.defaultDescription(AcquisitionStatus.INSPECTION_COMPLETED));
        String testsJson = toJson(request == null || request.tests() == null ? Map.of() : request.tests(), "{}");
        String photosJson = toJson(request == null || request.photos() == null ? List.of() : request.photos(), "[]");
        jdbc.update("""
                UPDATE selling_requests SET status = ?, inspection_completed_at = NOW(), inspected_by = ?,
                    inspection_result = ?, inspection_findings = ?, inspection_tests = CAST(? AS jsonb),
                    inspection_photos = CAST(? AS jsonb), customer_visible_message = ?, updated_at = NOW()
                WHERE id = ?
                """, target, actorId, result, request == null ? null : blankToNull(request.findings()),
                testsJson, photosJson, visible, id);
        insertHistory(id, row.status(), target, visible,
                request == null ? null : blankToNull(request.internalNotes()), actorId, "ADMIN");
        insertAudit(id, "INSPECTION_COMPLETED", actorId, "ADMIN", "Result=" + result
                + (request == null || request.findings() == null ? "" : " | " + request.findings()));
        notificationClient.notifyUser(row.customerId(), "SELLING_" + target,
                "Inspection " + result.toLowerCase(Locale.ROOT), visible, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail makeOfferAdmin(UUID actorId, UUID id, OfferRequest request) {
        RequestRow row = loadRow(id);
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Offer amount must be greater than zero.");
        }
        boolean revision = AcquisitionStatus.OFFER_MADE.equals(row.status());
        if (!revision && !AcquisitionStatus.INSPECTION_COMPLETED.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "An offer can only be made after inspection is completed.");
        }
        if (revision && row.customerDecision() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_ALREADY_DECIDED",
                    "The customer has already responded to the offer.");
        }
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        String notes = blankToNull(request.notes());
        String description = "RevoCart has made a final offer of INR " + amount + " for your device."
                + (notes == null ? "" : " " + notes) + " Please accept or decline the offer.";
        jdbc.update("""
                UPDATE selling_requests SET status = ?, offer_amount = ?, offer_currency = 'INR',
                    offer_notes = ?, offer_made_at = NOW(), offer_made_by = ?,
                    offer_version = offer_version + 1, customer_visible_message = ?, updated_at = NOW()
                WHERE id = ?
                """, AcquisitionStatus.OFFER_MADE, amount, notes, actorId, description, id);
        insertHistory(id, row.status(), AcquisitionStatus.OFFER_MADE, description,
                (revision ? "Offer revised. " : "") + "Offer amount INR " + amount, actorId, "ADMIN");
        insertAudit(id, revision ? "OFFER_REVISED" : "OFFER_MADE", actorId, "ADMIN",
                "Amount=" + amount + (notes == null ? "" : " | " + notes));
        notificationClient.notifyUser(row.customerId(), "SELLING_OFFER_MADE", "Offer ready for review",
                description, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail collectDeviceAdmin(UUID actorId, UUID id, CollectRequest request) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.CUSTOMER_ACCEPTED.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Device collection requires customer acceptance of the offer.");
        }
        String receipt = request != null && request.receiptReference() != null && !request.receiptReference().isBlank()
                ? request.receiptReference().trim() : reference("RC-RCPT");
        String description = AcquisitionStatus.defaultDescription(AcquisitionStatus.DEVICE_COLLECTED)
                + " Receipt: " + receipt + ".";
        jdbc.update("""
                UPDATE selling_requests SET status = ?, collected_by = ?, collected_at = NOW(),
                    collection_receipt = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """, AcquisitionStatus.DEVICE_COLLECTED, actorId, receipt, description, id);
        insertHistory(id, row.status(), AcquisitionStatus.DEVICE_COLLECTED, description,
                request == null ? null : blankToNull(request.notes()), actorId, "ADMIN");
        insertAudit(id, "DEVICE_COLLECTED", actorId, "ADMIN",
                "Receipt=" + receipt + (request == null || request.notes() == null ? "" : " | " + request.notes()));
        notificationClient.notifyUser(row.customerId(), "SELLING_DEVICE_COLLECTED", "Device collected",
                description, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail initiatePaymentAdmin(UUID actorId, UUID id) {
        RequestRow row = loadRow(id);
        if (!Set.of(AcquisitionStatus.DEVICE_COLLECTED, AcquisitionStatus.PAYMENT_FAILED).contains(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Payout can only be initiated after device collection or after a failed payment.");
        }
        String description = AcquisitionStatus.defaultDescription(AcquisitionStatus.PAYMENT_PENDING);
        jdbc.update("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """, AcquisitionStatus.PAYMENT_PENDING, description, id);
        insertHistory(id, row.status(), AcquisitionStatus.PAYMENT_PENDING, description,
                "Payout initiated by admin.", actorId, "ADMIN");
        insertAudit(id, "PAYMENT_INITIATED", actorId, "ADMIN", "Amount=" + row.offerAmount());
        notificationClient.notifyUser(row.customerId(), "SELLING_PAYMENT_PENDING", "Payout processing started",
                description, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail recordPaymentAdmin(UUID actorId, UUID id, RecordPaymentRequest request) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.PAYMENT_PENDING.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Payment can only be recorded while the request is PAYMENT_PENDING.");
        }
        if (row.offerAmount() == null || row.offerAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_AMOUNT_MISSING",
                    "An accepted offer amount is required before recording payment.");
        }
        String outcome = request == null || request.outcome() == null ? "COMPLETED"
                : request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("COMPLETED", "FAILED").contains(outcome)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_OUTCOME",
                    "Payment outcome must be COMPLETED or FAILED.");
        }
        String method = request == null || request.method() == null || request.method().isBlank()
                ? "BANK_TRANSFER" : request.method().trim().toUpperCase(Locale.ROOT);
        String reference = request == null ? null : blankToNull(request.reference());
        String failureReason = request == null ? null : blankToNull(request.failureReason());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sellingRequestId", id.toString());
        payload.put("sellingRequestReference", row.requestReference());
        payload.put("customerId", row.customerId().toString());
        payload.put("amount", row.offerAmount());
        payload.put("currency", row.offerCurrency() == null ? "INR" : row.offerCurrency());
        payload.put("method", method);
        payload.put("reference", reference);
        payload.put("outcome", outcome);
        payload.put("failureReason", failureReason);
        payload.put("recordedBy", actorId.toString());
        Map<String, Object> payment = paymentClient.recordSellingPayment(payload);
        String paymentRef = payment == null ? null : String.valueOf(payment.get("paymentReference"));
        String target = "COMPLETED".equals(outcome) ? AcquisitionStatus.PAYMENT_COMPLETED : AcquisitionStatus.PAYMENT_FAILED;
        String description = "COMPLETED".equals(outcome)
                ? "Your payout of INR " + row.offerAmount() + " has been completed."
                + (paymentRef == null ? "" : " Payment reference: " + paymentRef + ".")
                : "Your payout could not be completed."
                + (failureReason == null ? "" : " " + failureReason);
        jdbc.update("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """, target, description, id);
        insertHistory(id, row.status(), target, description,
                "Selling payment " + outcome + " | paymentReference=" + paymentRef + " | method=" + method,
                actorId, "ADMIN");
        insertAudit(id, "PAYMENT_" + outcome, actorId, "ADMIN",
                "paymentReference=" + paymentRef + " | method=" + method
                        + (failureReason == null ? "" : " | " + failureReason));
        notificationClient.notifyUser(row.customerId(), "SELLING_PAYMENT_" + outcome,
                "COMPLETED".equals(outcome) ? "Payout completed" : "Payout failed", description, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    // ------------------------------------------------------------------ Internal callbacks / stats

    @Transactional
    public void appointmentRescheduledInternal(UUID id, Map<String, Object> payload) {
        RequestRow row = loadRow(id);
        String start = String.valueOf(payload.get("scheduledStart"));
        String reason = payload.get("reason") == null ? "Visit rescheduled by RevoCart." : String.valueOf(payload.get("reason"));
        String actorIdValue = payload.get("actorId") == null ? null : String.valueOf(payload.get("actorId"));
        UUID actorId = actorIdValue == null ? null : safeUuid(actorIdValue);
        String description = "Your device visit has been rescheduled to " + start + ".";
        String target = row.status();
        String from = row.status();
        if (AcquisitionStatus.CONTACTED.equals(row.status())) {
            target = AcquisitionStatus.VISIT_SCHEDULED;
        }
        jdbc.update("UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?",
                target, description, id);
        insertHistory(id, from, target, description, reason, actorId, "ADMIN");
        insertAudit(id, "VISIT_RESCHEDULED_BY_OPERATIONS", actorId, "ADMIN",
                "NewStart=" + start + " | " + reason);
        notificationClient.notifyUser(row.customerId(), "SELLING_VISIT_RESCHEDULED", "Visit rescheduled",
                description, "SELLING_REQUEST", id);
    }

    @Transactional
    public void appointmentStatusInternal(UUID id, Map<String, Object> payload) {
        RequestRow row = loadRow(id);
        String status = payload.get("status") == null ? "" : String.valueOf(payload.get("status")).toUpperCase(Locale.ROOT);
        String reason = payload.get("reason") == null ? "Appointment " + status : String.valueOf(payload.get("reason"));
        String actorValue = payload.get("actorId") == null ? null : String.valueOf(payload.get("actorId"));
        UUID actorId = actorValue == null ? null : safeUuid(actorValue);
        if (Set.of("CANCELLED", "MISSED").contains(status)
                && AcquisitionStatus.VISIT_SCHEDULED.equals(row.status())) {
            String description = "The scheduled visit could not be completed: " + reason;
            jdbc.update("""
                    UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                    """, AcquisitionStatus.CUSTOMER_UNAVAILABLE, description, id);
            insertHistory(id, row.status(), AcquisitionStatus.CUSTOMER_UNAVAILABLE, description,
                    "Appointment " + status + ": " + reason, actorId, "ADMIN");
            insertAudit(id, "APPOINTMENT_" + status, actorId, "ADMIN", reason);
            notificationClient.notifyUser(row.customerId(), "SELLING_CUSTOMER_UNAVAILABLE",
                    "Visit not completed", description, "SELLING_REQUEST", id);
        } else {
            insertAudit(id, "APPOINTMENT_STATUS_" + status, actorId, "ADMIN", reason);
        }
    }

    @Transactional(readOnly = true)
    public AdminDetail getInternal(UUID id) {
        return buildAdminDetail(loadRow(id));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM selling_requests", Long.class);
        Long submittedToday = jdbc.queryForObject("""
                SELECT COUNT(*) FROM selling_requests WHERE created_at::date = CURRENT_DATE
                """, Long.class);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT status, COUNT(*) AS cnt FROM selling_requests GROUP BY status ORDER BY status")) {
            byStatus.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        Long offers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM selling_requests WHERE offer_made_at IS NOT NULL", Long.class);
        Long accepted = jdbc.queryForObject(
                "SELECT COUNT(*) FROM selling_requests WHERE customer_decision = 'ACCEPTED'", Long.class);
        Long completed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM selling_requests WHERE status = 'COMPLETED'", Long.class);
        Long open = jdbc.queryForObject("""
                SELECT COUNT(*) FROM selling_requests
                WHERE status NOT IN ('COMPLETED', 'REJECTED', 'CUSTOMER_CANCELLED', 'OFFER_DECLINED', 'INSPECTION_FAILED')
                """, Long.class);
        BigDecimal totalPayout = jdbc.queryForObject("""
                SELECT COALESCE(SUM(offer_amount), 0) FROM selling_requests
                WHERE status IN ('PAYMENT_COMPLETED', 'COMPLETED') AND customer_decision = 'ACCEPTED'
                """, BigDecimal.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRequests", total == null ? 0 : total);
        result.put("openRequests", open == null ? 0 : open);
        result.put("submittedToday", submittedToday == null ? 0 : submittedToday);
        result.put("offersMade", offers == null ? 0 : offers);
        result.put("offersAccepted", accepted == null ? 0 : accepted);
        result.put("completedRequests", completed == null ? 0 : completed);
        result.put("totalAcceptedPayoutValue", totalPayout == null ? BigDecimal.ZERO : totalPayout);
        result.put("statusCounts", byStatus);
        return result;
    }

    // ------------------------------------------------------------------ Detail builders

    private CustomerDetail buildCustomerDetail(RequestRow row) {
        boolean offerPending = AcquisitionStatus.OFFER_MADE.equals(row.status()) && row.customerDecision() == null;
        List<CustomerTimelineEntry> timeline = jdbc.query("""
                SELECT from_status, to_status, customer_visible_description, occurred_at
                FROM selling_request_status_history WHERE request_id = ? ORDER BY occurred_at ASC, id ASC
                """, (rs, n) -> new CustomerTimelineEntry(
                rs.getString("from_status"), rs.getString("to_status"),
                rs.getString("customer_visible_description"),
                toInstant(rs.getTimestamp("occurred_at"))), row.id());
        List<MessageResponse> messages = jdbc.query("""
                SELECT id, author_id, author_role, visibility, message, created_at
                FROM selling_request_messages WHERE request_id = ? AND visibility = 'CUSTOMER'
                ORDER BY created_at ASC, id ASC
                """, (rs, n) -> new MessageResponse(
                rs.getObject("id", UUID.class), rs.getObject("author_id", UUID.class),
                rs.getString("author_role"), rs.getString("visibility"), rs.getString("message"),
                toInstant(rs.getTimestamp("created_at"))), row.id());
        List<AttachmentResponse> attachments = loadAttachments(row.id(), false);
        AppointmentService.AppointmentResponse appointment = loadAppointmentSafe(row.id());
        return new CustomerDetail(
                row.id(), row.requestReference(), row.customerId(), row.status(),
                row.deviceCategory(), row.brand(), row.model(), row.variant(), row.storage(),
                row.purchaseYear(), maskImei(row.imeiSerial()),
                parseMap(row.conditionChecklist()), parseList(row.accessories()), row.customerNotes(),
                row.visitType(), row.preferredStoreId(), row.preferredStart(), row.preferredEnd(),
                row.addressLine1(), row.addressLine2(), row.city(), row.state(), row.pincode(),
                row.customerName(), row.customerPhone(), row.customerEmail(),
                row.customerVisibleMessage(), row.offerAmount(), row.offerCurrency(), row.offerNotes(),
                row.offerMadeAt(), row.customerDecision(), row.customerDecisionAt(), row.customerDecisionNote(),
                row.inspectionCompletedAt(), row.collectedAt(), row.collectionReceipt(),
                row.rejectionReason(), row.cancellationReason(),
                row.createdAt(), row.updatedAt(),
                offerPending, offerPending, AcquisitionStatus.canCustomerCancel(row.status()),
                timeline, messages, attachments, appointment
        );
    }

    private AdminDetail buildAdminDetail(RequestRow row) {
        List<AdminTimelineEntry> timeline = jdbc.query("""
                SELECT * FROM selling_request_status_history WHERE request_id = ? ORDER BY occurred_at ASC, id ASC
                """, (rs, n) -> new AdminTimelineEntry(
                rs.getObject("id", UUID.class), rs.getString("from_status"), rs.getString("to_status"),
                rs.getString("customer_visible_description"), rs.getString("internal_note"),
                rs.getObject("actor_id", UUID.class), rs.getString("actor_role"),
                toInstant(rs.getTimestamp("occurred_at"))), row.id());
        List<MessageResponse> messages = jdbc.query("""
                SELECT id, author_id, author_role, visibility, message, created_at
                FROM selling_request_messages WHERE request_id = ? ORDER BY created_at ASC, id ASC
                """, (rs, n) -> new MessageResponse(
                rs.getObject("id", UUID.class), rs.getObject("author_id", UUID.class),
                rs.getString("author_role"), rs.getString("visibility"), rs.getString("message"),
                toInstant(rs.getTimestamp("created_at"))), row.id());
        List<AuditEntry> audit = jdbc.query("""
                SELECT * FROM selling_request_audit_logs WHERE request_id = ? ORDER BY created_at ASC, id ASC
                """, (rs, n) -> new AuditEntry(
                rs.getObject("id", UUID.class), rs.getString("action"),
                rs.getObject("actor_id", UUID.class), rs.getString("actor_role"),
                rs.getString("details"), toInstant(rs.getTimestamp("created_at"))), row.id());
        List<AttachmentResponse> attachments = loadAttachments(row.id(), true);
        AppointmentService.AppointmentResponse appointment = loadAppointmentSafe(row.id());
        Set<String> allowed = AcquisitionStatus.allowedNext(row.status());
        List<String> genericAllowed = allowed.stream()
                .filter(AcquisitionStatus.GENERIC_ADMIN_TARGETS::contains).toList();
        return new AdminDetail(
                row.id(), row.requestReference(), row.customerId(), row.status(),
                row.deviceCategory(), row.brand(), row.model(), row.variant(), row.storage(),
                row.purchaseYear(), row.imeiSerial(), parseMap(row.conditionChecklist()),
                parseList(row.accessories()), row.customerNotes(),
                row.visitType(), row.preferredStoreId(), row.preferredStart(), row.preferredEnd(),
                row.addressLine1(), row.addressLine2(), row.city(), row.state(), row.pincode(),
                row.customerName(), row.customerPhone(), row.customerEmail(),
                row.customerVisibleMessage(), row.internalNotes(),
                row.offerAmount(), row.offerCurrency(), row.offerNotes(), row.offerMadeAt(), row.offerMadeBy(),
                row.customerDecision(), row.customerDecisionAt(), row.customerDecisionNote(), row.offerVersion(),
                row.inspectionStartedAt(), row.inspectionCompletedAt(), row.inspectedBy(),
                row.inspectionResult(), row.inspectionFindings(), parseMap(row.inspectionTests()),
                parseList(row.inspectionPhotos()),
                row.collectedBy(), row.collectedAt(), row.collectionReceipt(),
                row.rejectionReason(), row.cancellationReason(), row.createdAt(), row.updatedAt(),
                new ArrayList<>(allowed), genericAllowed,
                timeline, messages, attachments, audit, appointment
        );
    }

    private List<AttachmentResponse> loadAttachments(UUID requestId, boolean admin) {
        String prefix = admin ? "/api/v1/admin/selling-requests/" : "/api/v1/selling-requests/";
        return jdbc.query("""
                SELECT * FROM selling_request_attachments WHERE request_id = ? ORDER BY created_at ASC
                """, (rs, n) -> new AttachmentResponse(
                rs.getObject("id", UUID.class), rs.getString("attachment_type"),
                rs.getString("original_filename"), rs.getString("content_type"),
                rs.getLong("size_bytes"), toInstant(rs.getTimestamp("created_at")),
                prefix + requestId + "/attachments/" + rs.getObject("id", UUID.class) + "/download"),
                requestId);
    }

    private AppointmentService.AppointmentResponse loadAppointmentSafe(UUID id) {
        try {
            return appointmentService.getByRequestInternal(id);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private void intakeAcquiredDevice(RequestRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sellingRequestId", row.id().toString());
        payload.put("sellingRequestReference", row.requestReference());
        payload.put("deviceCategory", row.deviceCategory());
        payload.put("brand", row.brand());
        payload.put("model", row.model());
        payload.put("variant", row.variant());
        payload.put("storage", row.storage());
        payload.put("purchaseYear", row.purchaseYear());
        payload.put("imeiSerial", row.imeiSerial());
        payload.put("conditionChecklist", parseMap(row.conditionChecklist()));
        payload.put("conditionNotes", firstNonBlank(row.inspectionFindings(), row.customerNotes()));
        payload.put("inspectionResult", row.inspectionResult());
        payload.put("inspectionTests", parseMap(row.inspectionTests()));
        payload.put("acquisitionCost", row.offerAmount());
        payload.put("currency", row.offerCurrency());
        payload.put("customerId", row.customerId().toString());
        payload.put("customerName", row.customerName());
        payload.put("customerPhone", row.customerPhone());
        payload.put("city", row.city());
        payload.put("state", row.state());
        inventoryClient.intakeAcquiredDevice(payload);
        insertAudit(row.id(), "INVENTORY_INTAKE_CREATED", null, "SYSTEM",
                "Acquired device handed to inventory service for intake and quality workflow.");
    }

    // ------------------------------------------------------------------ DB helpers

    private RequestRow loadRow(UUID id) {
        List<RequestRow> rows = jdbc.query("SELECT * FROM selling_requests WHERE id = ?",
                (rs, n) -> mapRow(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        return rows.get(0);
    }

    private RequestRow mapRow(ResultSet rs) throws SQLException {
        return new RequestRow(
                rs.getObject("id", UUID.class), rs.getString("request_reference"),
                rs.getObject("customer_id", UUID.class), rs.getString("status"),
                rs.getString("device_category"), rs.getString("brand"), rs.getString("model"),
                rs.getString("variant"), rs.getString("storage"), (Integer) rs.getObject("purchase_year"),
                rs.getString("imei_serial"), rs.getString("condition_checklist"),
                rs.getString("accessories"), rs.getString("customer_notes"),
                rs.getString("visit_type"), rs.getObject("preferred_store_id", UUID.class),
                toInstant(rs.getTimestamp("preferred_start")), toInstant(rs.getTimestamp("preferred_end")),
                rs.getString("address_line1"), rs.getString("address_line2"),
                rs.getString("city"), rs.getString("state"), rs.getString("pincode"),
                rs.getString("customer_name"), rs.getString("customer_phone"), rs.getString("customer_email"),
                rs.getString("customer_visible_message"), rs.getString("internal_notes"),
                rs.getBigDecimal("offer_amount"), rs.getString("offer_currency"), rs.getString("offer_notes"),
                toInstant(rs.getTimestamp("offer_made_at")), rs.getObject("offer_made_by", UUID.class),
                rs.getString("customer_decision"), toInstant(rs.getTimestamp("customer_decision_at")),
                rs.getString("customer_decision_note"), rs.getInt("offer_version"),
                toInstant(rs.getTimestamp("inspection_started_at")),
                toInstant(rs.getTimestamp("inspection_completed_at")),
                rs.getObject("inspected_by", UUID.class), rs.getString("inspection_result"),
                rs.getString("inspection_findings"), rs.getString("inspection_tests"),
                rs.getString("inspection_photos"), rs.getObject("collected_by", UUID.class),
                toInstant(rs.getTimestamp("collected_at")), rs.getString("collection_receipt"),
                rs.getString("rejection_reason"), rs.getString("cancellation_reason"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private void insertHistory(UUID requestId, String from, String to, String visibleDescription,
                               String internalNote, UUID actorId, String actorRole) {
        jdbc.update("""
                INSERT INTO selling_request_status_history (id, request_id, from_status, to_status,
                    customer_visible_description, internal_note, actor_id, actor_role, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), requestId, from, to, visibleDescription,
                blankToNull(internalNote), actorId, actorRole);
    }

    private void insertAudit(UUID requestId, String action, UUID actorId, String actorRole, String details) {
        jdbc.update("""
                INSERT INTO selling_request_audit_logs (id, request_id, action, actor_id, actor_role, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), requestId, action, actorId, actorRole, blankToNull(details));
    }

    private void appendCommonFilters(StringBuilder where, List<Object> params, String status, String query,
                                     String unused) {
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (query != null && !query.isBlank()) {
            String trimmed = query.trim();
            String like = "%" + trimmed.toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(r.request_reference) LIKE ? OR LOWER(r.customer_name) LIKE ? " +
                    "OR COALESCE(r.customer_phone, '') LIKE ? OR LOWER(r.brand) LIKE ? OR LOWER(r.model) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add("%" + trimmed + "%");
            params.add(like);
            params.add(like);
        }
    }

    private void validateCreate(CreateSellingRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Selling request details are required.");
        }
        require(request.deviceCategory(), "Device category is required.");
        require(request.brand(), "Brand is required.");
        require(request.model(), "Model is required.");
        require(request.visitType(), "Visit type is required.");
        require(request.customerName(), "Your name is required.");
        require(request.customerPhone(), "Phone number is required.");
        if (request.preferredStart() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Preferred visit time is required.");
        }
        String visitType = request.visitType().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("HOME_VISIT", "STORE_VISIT").contains(visitType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VISIT_TYPE",
                    "Visit type must be HOME_VISIT or STORE_VISIT.");
        }
        if (request.purchaseYear() != null && (request.purchaseYear() < 2000
                || request.purchaseYear() > LocalDate.now().getYear() + 1)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PURCHASE_YEAR", "Purchase year is not valid.");
        }
        if (request.customerEmail() != null && !request.customerEmail().isBlank()
                && !request.customerEmail().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "Email address is not valid.");
        }
        if (request.customerPhone().trim().length() < 8 || request.customerPhone().trim().length() > 20) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone number is not valid.");
        }
    }

    private String normalizeStatus(String value) {
        String status = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!AcquisitionStatus.isKnown(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Unknown selling request status.");
        }
        return status;
    }

    private String maskImei(String imei) {
        if (imei == null || imei.isBlank()) {
            return null;
        }
        String trimmed = imei.trim();
        return trimmed.length() <= 4 ? "****" : "**** **** " + trimmed.substring(trimmed.length() - 4);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> value = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
            return value == null ? Map.of() : value;
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> value = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            return value == null ? List.of() : value;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object value, String fallback) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private UUID safeUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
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

    private Instant toInstantNow() {
        return Instant.now();
    }

    // ------------------------------------------------------------------ Records

    private record RequestRow(
            UUID id, String requestReference, UUID customerId, String status,
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, String conditionChecklist, String accessories,
            String customerNotes, String visitType, UUID preferredStoreId, Instant preferredStart,
            Instant preferredEnd, String addressLine1, String addressLine2, String city, String state,
            String pincode, String customerName, String customerPhone, String customerEmail,
            String customerVisibleMessage, String internalNotes, BigDecimal offerAmount, String offerCurrency,
            String offerNotes, Instant offerMadeAt, UUID offerMadeBy, String customerDecision,
            Instant customerDecisionAt, String customerDecisionNote, int offerVersion,
            Instant inspectionStartedAt, Instant inspectionCompletedAt, UUID inspectedBy,
            String inspectionResult, String inspectionFindings, String inspectionTests,
            String inspectionPhotos, UUID collectedBy, Instant collectedAt, String collectionReceipt,
            String rejectionReason, String cancellationReason, Instant createdAt, Instant updatedAt
    ) {
    }

    public record CreateSellingRequest(
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes,
            String visitType, UUID preferredStoreId, Instant preferredStart, Instant preferredEnd,
            String addressLine1, String addressLine2, String city, String state, String pincode,
            String customerName, String customerPhone, String customerEmail
    ) {
    }

    public record DecisionRequest(String note) {
    }

    public record CancelRequest(String reason) {
    }

    public record StatusUpdateRequest(String status, String note, String customerVisibleMessage, String internalNote) {
    }

    public record NotesRequest(String internalNotes, String customerVisibleMessage) {
    }

    public record MessageRequest(String message, String visibility) {
    }

    public record ScheduleRequest(Instant scheduledStart, Instant scheduledEnd, UUID storeId,
                                  String notes) {
    }

    public record StartInspectionRequest(String notes) {
    }

    public record CompleteInspectionRequest(String result, String findings,
                                            Map<String, Object> tests, List<String> photos,
                                            String customerVisibleMessage, String internalNotes) {
    }

    public record OfferRequest(BigDecimal amount, String notes) {
    }

    public record CollectRequest(String receiptReference, String notes) {
    }

    public record RecordPaymentRequest(String outcome, String method, String reference,
                                       String failureReason) {
    }

    public record CustomerSummary(UUID id, String requestReference, String status, String deviceCategory,
                                  String brand, String model, String variant, String visitType,
                                  Instant preferredStart, BigDecimal offerAmount, String offerCurrency,
                                  String customerDecision, int attachmentCount,
                                  Instant createdAt, Instant updatedAt) {
    }

    public record AdminSummary(UUID id, String requestReference, UUID customerId, String customerName,
                               String customerPhone, String status, String deviceCategory,
                               String brand, String model, String visitType, Instant preferredStart,
                               BigDecimal offerAmount, String offerCurrency, String customerDecision,
                               int attachmentCount, Instant createdAt, Instant updatedAt) {
    }

    public record CustomerTimelineEntry(String fromStatus, String toStatus, String description,
                                        Instant occurredAt) {
    }

    public record AdminTimelineEntry(UUID id, String fromStatus, String toStatus, String description,
                                     String internalNote, UUID actorId, String actorRole,
                                     Instant occurredAt) {
    }

    public record MessageResponse(UUID id, UUID authorId, String authorRole, String visibility,
                                  String message, Instant createdAt) {
    }

    public record AttachmentResponse(UUID id, String attachmentType, String originalFilename,
                                     String contentType, long sizeBytes, Instant createdAt,
                                     String downloadUrl) {
    }

    public record AuditEntry(UUID id, String action, UUID actorId, String actorRole,
                             String details, Instant createdAt) {
    }

    public record CustomerDetail(
            UUID id, String requestReference, UUID customerId, String status,
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiMasked, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes, String visitType, UUID preferredStoreId,
            Instant preferredStart, Instant preferredEnd, String addressLine1, String addressLine2,
            String city, String state, String pincode, String customerName, String customerPhone,
            String customerEmail, String customerVisibleMessage, BigDecimal offerAmount,
            String offerCurrency, String offerNotes, Instant offerMadeAt, String customerDecision,
            Instant customerDecisionAt, String customerDecisionNote, Instant inspectionCompletedAt,
            Instant collectedAt, String collectionReceipt, String rejectionReason,
            String cancellationReason, Instant createdAt, Instant updatedAt,
            boolean canAcceptOffer, boolean canDeclineOffer, boolean canCancel,
            List<CustomerTimelineEntry> timeline, List<MessageResponse> messages,
            List<AttachmentResponse> attachments, AppointmentService.AppointmentResponse appointment
    ) {
    }

    public record AdminDetail(
            UUID id, String requestReference, UUID customerId, String status,
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes, String visitType, UUID preferredStoreId,
            Instant preferredStart, Instant preferredEnd, String addressLine1, String addressLine2,
            String city, String state, String pincode, String customerName, String customerPhone,
            String customerEmail, String customerVisibleMessage, String internalNotes,
            BigDecimal offerAmount, String offerCurrency, String offerNotes, Instant offerMadeAt,
            UUID offerMadeBy, String customerDecision, Instant customerDecisionAt,
            String customerDecisionNote, int offerVersion, Instant inspectionStartedAt,
            Instant inspectionCompletedAt, UUID inspectedBy, String inspectionResult,
            String inspectionFindings, Map<String, Object> inspectionTests,
            List<String> inspectionPhotos, UUID collectedBy, Instant collectedAt,
            String collectionReceipt, String rejectionReason, String cancellationReason,
            Instant createdAt, Instant updatedAt, List<String> allowedTransitions,
            List<String> genericTransitions, List<AdminTimelineEntry> timeline,
            List<MessageResponse> messages, List<AttachmentResponse> attachments,
            List<AuditEntry> audit, AppointmentService.AppointmentResponse appointment
    ) {
    }

    public record AttachmentDownload(Resource resource, String originalFilename, String contentType) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
