package com.revocart.operations.repository;

import com.revocart.operations.service.AcquisitionUploadService;
import com.revocart.operations.storage.StorageVisibility;
import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.dto.request.CancelRequest;
import com.revocart.operations.dto.request.CollectRequest;
import com.revocart.operations.dto.request.CompleteInspectionRequest;
import com.revocart.operations.dto.request.CreateSellingRequest;
import com.revocart.operations.dto.request.MessageRequest;
import com.revocart.operations.dto.request.NotesRequest;
import com.revocart.operations.dto.request.RecordPaymentRequest;
import com.revocart.operations.dto.request.ScheduleRequest;
import com.revocart.operations.dto.request.StartInspectionRequest;
import com.revocart.operations.dto.request.StatusUpdateRequest;
import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AdminDetail;
import com.revocart.operations.dto.response.AdminSummary;
import com.revocart.operations.dto.response.AdminTimelineEntry;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AttachmentDownload;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.AuditEntry;
import com.revocart.operations.dto.response.CustomerDetail;
import com.revocart.operations.dto.response.CustomerSummary;
import com.revocart.operations.dto.response.CustomerTimelineEntry;
import com.revocart.operations.dto.response.MessageResponse;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.dto.response.StoredFile;
import com.revocart.operations.service.AcquisitionStatus;
import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.client.NotificationInternalClient;
import com.revocart.operations.client.PaymentInternalClient;
import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
public class SellingRequestRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> ACTIVE_UPLOAD_STATUSES = Set.of(
            AcquisitionStatus.SUBMITTED, AcquisitionStatus.UNDER_REVIEW, AcquisitionStatus.CONTACT_PENDING,
            AcquisitionStatus.CONTACTED, AcquisitionStatus.VISIT_SCHEDULED, AcquisitionStatus.INSPECTION_IN_PROGRESS,
            AcquisitionStatus.INSPECTION_COMPLETED, AcquisitionStatus.OFFER_MADE,
            AcquisitionStatus.CUSTOMER_ACCEPTED, AcquisitionStatus.DEVICE_COLLECTED,
            AcquisitionStatus.PAYMENT_PENDING, AcquisitionStatus.PAYMENT_FAILED);

    private final EntityManager em;
    private final AppointmentService appointmentService;
    private final PaymentInternalClient paymentClient;
    private final NotificationInternalClient notificationClient;
    private final InventoryInternalClient inventoryClient;
    private final AcquisitionUploadService uploadService;
    private final ObjectMapper objectMapper;

    public SellingRequestRepository(EntityManager em,
                                 AppointmentService appointmentService,
                                 PaymentInternalClient paymentClient,
                                 NotificationInternalClient notificationClient,
                                 InventoryInternalClient inventoryClient,
                                 AcquisitionUploadService uploadService,
                                 ObjectMapper objectMapper) {
        this.em = em;
        this.appointmentService = appointmentService;
        this.paymentClient = paymentClient;
        this.notificationClient = notificationClient;
        this.inventoryClient = inventoryClient;
        this.uploadService = uploadService;
        this.objectMapper = objectMapper;
    }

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

        em.createNativeQuery("""
                INSERT INTO selling_requests (id, request_reference, customer_id, status,
                    device_category, brand, model, variant, storage, purchase_year, imei_serial,
                    condition_checklist, accessories, customer_notes, visit_type, preferred_store_id,
                    preferred_date, preferred_start, preferred_end, address_line1, address_line2,
                    city, state, pincode, customer_name, customer_phone, customer_email,
                    customer_visible_message, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, reference).setParameter(3, customerId)
                .setParameter(4, AcquisitionStatus.SUBMITTED)
                .setParameter(5, request.deviceCategory().trim().toUpperCase(Locale.ROOT))
                .setParameter(6, request.brand().trim()).setParameter(7, request.model().trim())
                .setParameter(8, blankToNull(request.variant())).setParameter(9, blankToNull(request.storage()))
                .setParameter(10, request.purchaseYear()).setParameter(11, blankToNull(request.imeiSerial()))
                .setParameter(12, checklistJson).setParameter(13, accessoriesJson).setParameter(14, notes)
                .setParameter(15, visitType).setParameter(16, request.preferredStoreId())
                .setParameter(17, start.atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate())
                .setParameter(18, Timestamp.from(start)).setParameter(19, Timestamp.from(end))
                .setParameter(20, blankToNull(request.addressLine1())).setParameter(21, blankToNull(request.addressLine2()))
                .setParameter(22, blankToNull(request.city())).setParameter(23, blankToNull(request.state()))
                .setParameter(24, blankToNull(request.pincode())).setParameter(25, request.customerName().trim())
                .setParameter(26, request.customerPhone().trim()).setParameter(27, blankToNull(request.customerEmail()))
                .setParameter(28, visibleMessage).executeUpdate();
        insertHistory(id, null, AcquisitionStatus.SUBMITTED, visibleMessage,
                "Selling request created by customer.", customerId, "BUYER");
        insertAudit(id, "REQUEST_CREATED", customerId, "BUYER", "Reference " + reference);

        appointmentService.upsertInternal(new UpsertAppointmentRequest(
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
        Long total = singleLong("SELECT COUNT(*) FROM selling_requests r" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize); pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery("""
                SELECT r.*, (SELECT COUNT(*) FROM selling_request_attachments a WHERE a.request_id = r.id) AS attachment_count
                FROM selling_requests r
                """ + where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) q.setParameter(i + 1, pageParams.get(i));
        List<Tuple> rows = q.getResultList();
        List<CustomerSummary> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(new CustomerSummary(
                    t.get("id", UUID.class), t.get("request_reference", String.class),
                    t.get("status", String.class), t.get("device_category", String.class),
                    t.get("brand", String.class), t.get("model", String.class), t.get("variant", String.class),
                    t.get("visit_type", String.class), toInstant(t.get("preferred_start")),
                    t.get("offer_amount", BigDecimal.class), t.get("offer_currency", String.class),
                    t.get("customer_decision", String.class), ((Number) t.get("attachment_count")).intValue(),
                    toInstant(t.get("created_at")), toInstant(t.get("updated_at"))));
        }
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
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, cancellation_reason = ?,
                    customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, AcquisitionStatus.CUSTOMER_CANCELLED).setParameter(2, reason)
                .setParameter(3, description).setParameter(4, id).executeUpdate();
        insertHistory(id, row.status(), AcquisitionStatus.CUSTOMER_CANCELLED, description,
                "Customer cancelled request." + (reason == null ? "" : " Reason: " + reason), customerId, "BUYER");
        insertAudit(id, "REQUEST_CANCELLED_BY_CUSTOMER", customerId, "BUYER", reason);
        try {
            appointmentService.cancelByRequestInternal(id,
                    reason == null ? "Selling request cancelled by customer." : reason, customerId, "BUYER");
        } catch (RuntimeException ignored) {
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
        StoredFile stored = uploadService.store(file, StorageVisibility.PRIVATE);
        UUID attachmentId = UUID.randomUUID();
        try {
            em.createNativeQuery("""
                    INSERT INTO selling_request_attachments (id, request_id, uploaded_by, uploaded_by_role,
                        attachment_type, original_filename, content_type, size_bytes, storage_key,
                        storage_visibility, storage_bucket, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                    """)
                    .setParameter(1, attachmentId).setParameter(2, id).setParameter(3, userId)
                    .setParameter(4, role).setParameter(5, type).setParameter(6, stored.originalFilename())
                    .setParameter(7, stored.contentType()).setParameter(8, stored.sizeBytes())
                    .setParameter(9, stored.storageKey())
                    .setParameter(10, stored.visibility().name())
                    .setParameter(11, stored.bucket()).executeUpdate();
        } catch (RuntimeException ex) {
            uploadService.deleteQuietly(stored.storageKey(), stored.visibility(), stored.bucket());
            throw ex;
        }
        insertAudit(id, "ATTACHMENT_UPLOADED", userId, role,
                "Attachment " + attachmentId + " (" + stored.originalFilename() + ", " + stored.sizeBytes() + " bytes)");
        return new AttachmentResponse(attachmentId, type, stored.originalFilename(), stored.contentType(),
                stored.sizeBytes(), Instant.now(), "/api/v1/selling-requests/" + id + "/attachments/" + attachmentId + "/download");
    }

    @Transactional(readOnly = true)
    public AttachmentDownload downloadAttachment(UUID userId, boolean admin, UUID id, UUID attachmentId) {
        RequestRow row = loadRow(id);
        if (!admin && !row.customerId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        Query q = em.createNativeQuery("""
                SELECT * FROM selling_request_attachments WHERE id = ? AND request_id = ?
                """, Tuple.class);
        q.setParameter(1, attachmentId).setParameter(2, id);
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTACHMENT_NOT_FOUND", "Attachment was not found.");
        }
        Tuple t = rows.get(0);
        String visibility = t.get("storage_visibility", String.class);
        String bucket = t.get("storage_bucket", String.class);
        return new AttachmentDownload(uploadService.load(t.get("storage_key", String.class),
                StorageVisibility.from(visibility), bucket),
                t.get("original_filename", String.class), t.get("content_type", String.class));
    }

    @Transactional
    public void deleteAttachment(UUID userId, String role, UUID id, UUID attachmentId) {
        RequestRow row = loadRow(id);
        boolean admin = "ADMIN".equals(role);
        if (!admin && !row.customerId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        if (!admin && !ACTIVE_UPLOAD_STATUSES.contains(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "ATTACHMENT_NOT_ALLOWED",
                    "Files can no longer be changed on this selling request.");
        }
        Query q = em.createNativeQuery("""
                SELECT * FROM selling_request_attachments WHERE id = ? AND request_id = ?
                """, Tuple.class);
        q.setParameter(1, attachmentId).setParameter(2, id);
        List<Tuple> rows = q.getResultList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTACHMENT_NOT_FOUND", "Attachment was not found.");
        }
        Tuple t = rows.get(0);
        String storageKey = t.get("storage_key", String.class);
        String visibility = t.get("storage_visibility", String.class);
        String bucket = t.get("storage_bucket", String.class);
        int deleted = em.createNativeQuery(
                "DELETE FROM selling_request_attachments WHERE id = ? AND request_id = ?")
                .setParameter(1, attachmentId).setParameter(2, id).executeUpdate();
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ATTACHMENT_NOT_FOUND", "Attachment was not found.");
        }
        uploadService.deleteQuietly(storageKey, StorageVisibility.from(visibility), bucket);
        insertAudit(id, "ATTACHMENT_DELETED", userId, role,
                "Attachment " + attachmentId + " deleted");
    }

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
        Long total = singleLong("SELECT COUNT(*) FROM selling_requests r" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize); pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery("""
                SELECT r.*, (SELECT COUNT(*) FROM selling_request_attachments a WHERE a.request_id = r.id) AS attachment_count
                FROM selling_requests r
                """ + where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) q.setParameter(i + 1, pageParams.get(i));
        List<Tuple> rows = q.getResultList();
        List<AdminSummary> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(new AdminSummary(
                    t.get("id", UUID.class), t.get("request_reference", String.class),
                    t.get("customer_id", UUID.class), t.get("customer_name", String.class),
                    t.get("customer_phone", String.class), t.get("status", String.class),
                    t.get("device_category", String.class), t.get("brand", String.class), t.get("model", String.class),
                    t.get("visit_type", String.class), toInstant(t.get("preferred_start")),
                    t.get("offer_amount", BigDecimal.class), t.get("offer_currency", String.class),
                    t.get("customer_decision", String.class), ((Number) t.get("attachment_count")).intValue(),
                    toInstant(t.get("created_at")), toInstant(t.get("updated_at"))));
        }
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
            em.createNativeQuery("UPDATE selling_requests SET rejection_reason = ? WHERE id = ?")
                    .setParameter(1, request.note()).setParameter(2, id).executeUpdate();
        }
        if (AcquisitionStatus.CUSTOMER_CANCELLED.equals(target)) {
            em.createNativeQuery("UPDATE selling_requests SET cancellation_reason = COALESCE(?, cancellation_reason) WHERE id = ?")
                    .setParameter(1, request.note()).setParameter(2, id).executeUpdate();
        }
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, visible).setParameter(3, id).executeUpdate();
        insertHistory(id, row.status(), target, visible, internal, actorId, "ADMIN");
        insertAudit(id, "STATUS_CHANGED", actorId, "ADMIN", row.status() + " -> " + target + (internal == null ? "" : " | " + internal));
        notificationClient.notifyUser(row.customerId(), "SELLING_" + target, "Selling request updated",
                visible, "SELLING_REQUEST", id);
        if (AcquisitionStatus.CUSTOMER_CANCELLED.equals(target) || AcquisitionStatus.REJECTED.equals(target)
                || AcquisitionStatus.CUSTOMER_UNAVAILABLE.equals(target)) {
            try {
                appointmentService.cancelByRequestInternal(id, visible, actorId, "ADMIN");
            } catch (RuntimeException ignored) {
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
        Long existing = singleLong("""
                SELECT COUNT(*) FROM selling_request_audit_logs
                WHERE request_id = ? AND action = 'INVENTORY_INTAKE_CREATED'
                """, id);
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
        em.createNativeQuery("""
                INSERT INTO acquisition_corrections (id, selling_request_id, field_name, corrected_value, reason, recorded_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, correctionId).setParameter(2, id).setParameter(3, field)
                .setParameter(4, value).setParameter(5, reason).setParameter(6, actorId).executeUpdate();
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
        List<Tuple> rows = queryTuples("""
                SELECT id, selling_request_id, field_name, corrected_value, reason, recorded_by, created_at
                FROM acquisition_corrections WHERE selling_request_id = ? ORDER BY created_at ASC
                """, id);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Tuple t : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.get("id", UUID.class));
            m.put("sellingRequestId", t.get("selling_request_id", UUID.class));
            m.put("fieldName", t.get("field_name", String.class));
            m.put("correctedValue", t.get("corrected_value", String.class));
            m.put("reason", t.get("reason", String.class));
            m.put("recordedBy", t.get("recorded_by", UUID.class));
            m.put("createdAt", toInstant(t.get("created_at")));
            result.add(m);
        }
        return result;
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
        List<Tuple> rows = queryTuples(sql.toString(), params.toArray());
        List<Map<String, Object>> result = new ArrayList<>();
        for (Tuple t : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.get("id", UUID.class));
            m.put("requestReference", t.get("request_reference", String.class));
            m.put("status", t.get("status", String.class));
            m.put("visitType", t.get("visit_type", String.class));
            m.put("deviceCategory", t.get("device_category", String.class));
            m.put("brand", t.get("brand", String.class));
            m.put("model", t.get("model", String.class));
            m.put("customerName", t.get("customer_name", String.class));
            m.put("customerPhone", t.get("customer_phone", String.class));
            m.put("offerAmount", t.get("offer_amount", BigDecimal.class));
            m.put("offerCurrency", t.get("offer_currency", String.class));
            m.put("customerDecision", t.get("customer_decision", String.class));
            m.put("inspectionResult", t.get("inspection_result", String.class));
            m.put("collectionReceipt", t.get("collection_receipt", String.class));
            m.put("createdAt", toInstant(t.get("created_at")));
            m.put("updatedAt", toInstant(t.get("updated_at")));
            result.add(m);
        }
        return result;
    }

    @Transactional
    public AdminDetail updateNotesAdmin(UUID actorId, UUID id, NotesRequest request) {
        RequestRow row = loadRow(id);
        String internal = request == null ? null : blankToNull(request.internalNotes());
        String visible = request == null ? null : blankToNull(request.customerVisibleMessage());
        if (internal != null) {
            em.createNativeQuery("UPDATE selling_requests SET internal_notes = ?, updated_at = NOW() WHERE id = ?")
                    .setParameter(1, internal).setParameter(2, id).executeUpdate();
            insertAudit(id, "INTERNAL_NOTE_UPDATED", actorId, "ADMIN", internal);
        }
        if (visible != null) {
            em.createNativeQuery("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?")
                    .setParameter(1, visible).setParameter(2, id).executeUpdate();
            em.createNativeQuery("""
                    INSERT INTO selling_request_messages (id, request_id, author_id, author_role, visibility, message, created_at)
                    VALUES (?, ?, ?, 'ADMIN', 'CUSTOMER', ?, NOW())
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, id).setParameter(3, actorId)
                    .setParameter(4, visible).executeUpdate();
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
        em.createNativeQuery("""
                INSERT INTO selling_request_messages (id, request_id, author_id, author_role, visibility, message, created_at)
                VALUES (?, ?, ?, 'ADMIN', ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, id).setParameter(3, actorId)
                .setParameter(4, visibility).setParameter(5, message).executeUpdate();
        if ("CUSTOMER".equals(visibility)) {
            em.createNativeQuery("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?")
                    .setParameter(1, message).setParameter(2, id).executeUpdate();
            notificationClient.notifyUser(row.customerId(), "SELLING_MESSAGE", "Update on " + row.requestReference(),
                    message, "SELLING_REQUEST", id);
        } else {
            em.createNativeQuery("UPDATE selling_requests SET updated_at = NOW() WHERE id = ?")
                    .setParameter(1, id).executeUpdate();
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
        appointmentService.upsertInternal(new UpsertAppointmentRequest(
                id, row.requestReference(), row.customerId(), row.customerName(), row.customerPhone(),
                row.visitType(), start, end, storeId, row.addressLine1(), row.addressLine2(),
                row.city(), row.state(), row.pincode(), request.notes(),
                wasScheduled ? "Visit rescheduled by RevoCart." : "Visit confirmed by RevoCart.",
                actorId, "ADMIN"));

        if (!wasScheduled) {
            String description = "Your device visit has been confirmed for " + start + ".";
            em.createNativeQuery("""
                    UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                    """)
                    .setParameter(1, AcquisitionStatus.VISIT_SCHEDULED).setParameter(2, description)
                    .setParameter(3, id).executeUpdate();
            insertHistory(id, row.status(), AcquisitionStatus.VISIT_SCHEDULED, description,
                    request.notes(), actorId, "ADMIN");
            insertAudit(id, "VISIT_SCHEDULED", actorId, "ADMIN", "Start=" + start);
            notificationClient.notifyUser(row.customerId(), "SELLING_VISIT_SCHEDULED", "Visit scheduled",
                    description, "SELLING_REQUEST", id);
        } else {
            String description = "Your device visit has been rescheduled to " + start + ".";
            em.createNativeQuery("UPDATE selling_requests SET customer_visible_message = ?, updated_at = NOW() WHERE id = ?")
                    .setParameter(1, description).setParameter(2, id).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, inspection_started_at = NOW(),
                    inspected_by = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, AcquisitionStatus.INSPECTION_IN_PROGRESS).setParameter(2, actorId)
                .setParameter(3, visible).setParameter(4, id).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, inspection_completed_at = NOW(), inspected_by = ?,
                    inspection_result = ?, inspection_findings = ?, inspection_tests = CAST(? AS jsonb),
                    inspection_photos = CAST(? AS jsonb), customer_visible_message = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, actorId).setParameter(3, result)
                .setParameter(4, request == null ? null : blankToNull(request.findings()))
                .setParameter(5, testsJson).setParameter(6, photosJson).setParameter(7, visible)
                .setParameter(8, id).executeUpdate();
        insertHistory(id, row.status(), target, visible,
                request == null ? null : blankToNull(request.internalNotes()), actorId, "ADMIN");
        insertAudit(id, "INSPECTION_COMPLETED", actorId, "ADMIN", "Result=" + result
                + (request == null || request.findings() == null ? "" : " | " + request.findings()));
        notificationClient.notifyUser(row.customerId(), "SELLING_" + target,
                "Inspection " + result.toLowerCase(Locale.ROOT), visible, "SELLING_REQUEST", id);
        return buildAdminDetail(loadRow(id));
    }

    @Transactional
    public AdminDetail collectDeviceAdmin(UUID actorId, UUID id, CollectRequest request) {
        RequestRow row = loadRow(id);
        if (!AcquisitionStatus.INSPECTION_COMPLETED.equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Device collection requires a completed inspection.");
        }
        String receipt = request != null && request.receiptReference() != null && !request.receiptReference().isBlank()
                ? request.receiptReference().trim() : reference("RC-RCPT");
        String description = AcquisitionStatus.defaultDescription(AcquisitionStatus.DEVICE_COLLECTED)
                + " Receipt: " + receipt + ".";
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, collected_by = ?, collected_at = NOW(),
                    collection_receipt = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, AcquisitionStatus.DEVICE_COLLECTED).setParameter(2, actorId)
                .setParameter(3, receipt).setParameter(4, description).setParameter(5, id).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, AcquisitionStatus.PAYMENT_PENDING).setParameter(2, description)
                .setParameter(3, id).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, description).setParameter(3, id).executeUpdate();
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
        em.createNativeQuery("UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, target).setParameter(2, description).setParameter(3, id).executeUpdate();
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
            em.createNativeQuery("""
                    UPDATE selling_requests SET status = ?, customer_visible_message = ?, updated_at = NOW() WHERE id = ?
                    """)
                    .setParameter(1, AcquisitionStatus.CUSTOMER_UNAVAILABLE).setParameter(2, description)
                    .setParameter(3, id).executeUpdate();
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
        Long total = singleLong("SELECT COUNT(*) FROM selling_requests");
        Long submittedToday = singleLong("SELECT COUNT(*) FROM selling_requests WHERE created_at::date = CURRENT_DATE");
        Map<String, Long> byStatus = new LinkedHashMap<>();
        List<Tuple> statusRows = queryTuples("SELECT status, COUNT(*) AS cnt FROM selling_requests GROUP BY status ORDER BY status");
        for (Tuple t : statusRows) {
            byStatus.put(String.valueOf(t.get("status")), ((Number) t.get("cnt")).longValue());
        }
        Long offers = singleLong("SELECT COUNT(*) FROM selling_requests WHERE offer_made_at IS NOT NULL");
        Long accepted = singleLong("SELECT COUNT(*) FROM selling_requests WHERE customer_decision = 'ACCEPTED'");
        Long completed = singleLong("SELECT COUNT(*) FROM selling_requests WHERE status = 'COMPLETED'");
        Long open = singleLong("""
                SELECT COUNT(*) FROM selling_requests
                WHERE status NOT IN ('COMPLETED', 'REJECTED', 'CUSTOMER_CANCELLED', 'OFFER_DECLINED', 'INSPECTION_FAILED')
                """);
        BigDecimal totalPayout = singleBigDecimal("""
                SELECT COALESCE(SUM(offer_amount), 0) FROM selling_requests
                WHERE status IN ('PAYMENT_COMPLETED', 'COMPLETED') AND customer_decision = 'ACCEPTED'
                """);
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

    private CustomerDetail buildCustomerDetail(RequestRow row) {
        boolean offerPending = AcquisitionStatus.OFFER_MADE.equals(row.status()) && row.customerDecision() == null;
        List<Tuple> timelineRows = queryTuples("""
                SELECT from_status, to_status, customer_visible_description, occurred_at
                FROM selling_request_status_history WHERE request_id = ? ORDER BY occurred_at ASC, id ASC
                """, row.id());
        List<CustomerTimelineEntry> timeline = new ArrayList<>();
        for (Tuple t : timelineRows) {
            timeline.add(new CustomerTimelineEntry(t.get("from_status", String.class),
                    t.get("to_status", String.class), t.get("customer_visible_description", String.class),
                    toInstant(t.get("occurred_at"))));
        }
        List<Tuple> msgRows = queryTuples("""
                SELECT id, author_id, author_role, visibility, message, created_at
                FROM selling_request_messages WHERE request_id = ? AND visibility = 'CUSTOMER'
                ORDER BY created_at ASC, id ASC
                """, row.id());
        List<MessageResponse> messages = new ArrayList<>();
        for (Tuple t : msgRows) {
            messages.add(new MessageResponse(t.get("id", UUID.class), t.get("author_id", UUID.class),
                    t.get("author_role", String.class), t.get("visibility", String.class),
                    t.get("message", String.class), toInstant(t.get("created_at"))));
        }
        List<AttachmentResponse> attachments = loadAttachments(row.id(), false);
        AppointmentResponse appointment = loadAppointmentSafe(row.id());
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
        List<Tuple> timelineRows = queryTuples("""
                SELECT * FROM selling_request_status_history WHERE request_id = ? ORDER BY occurred_at ASC, id ASC
                """, row.id());
        List<AdminTimelineEntry> timeline = new ArrayList<>();
        for (Tuple t : timelineRows) {
            timeline.add(new AdminTimelineEntry(t.get("id", UUID.class), t.get("from_status", String.class),
                    t.get("to_status", String.class), t.get("customer_visible_description", String.class),
                    t.get("internal_note", String.class), t.get("actor_id", UUID.class),
                    t.get("actor_role", String.class), toInstant(t.get("occurred_at"))));
        }
        List<Tuple> msgRows = queryTuples("""
                SELECT id, author_id, author_role, visibility, message, created_at
                FROM selling_request_messages WHERE request_id = ? ORDER BY created_at ASC, id ASC
                """, row.id());
        List<MessageResponse> messages = new ArrayList<>();
        for (Tuple t : msgRows) {
            messages.add(new MessageResponse(t.get("id", UUID.class), t.get("author_id", UUID.class),
                    t.get("author_role", String.class), t.get("visibility", String.class),
                    t.get("message", String.class), toInstant(t.get("created_at"))));
        }
        List<Tuple> auditRows = queryTuples("""
                SELECT * FROM selling_request_audit_logs WHERE request_id = ? ORDER BY created_at ASC, id ASC
                """, row.id());
        List<AuditEntry> audit = new ArrayList<>();
        for (Tuple t : auditRows) {
            audit.add(new AuditEntry(t.get("id", UUID.class), t.get("action", String.class),
                    t.get("actor_id", UUID.class), t.get("actor_role", String.class),
                    t.get("details", String.class), toInstant(t.get("created_at"))));
        }
        List<AttachmentResponse> attachments = loadAttachments(row.id(), true);
        AppointmentResponse appointment = loadAppointmentSafe(row.id());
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
        List<Tuple> rows = queryTuples("SELECT * FROM selling_request_attachments WHERE request_id = ? ORDER BY created_at ASC",
                requestId);
        List<AttachmentResponse> result = new ArrayList<>();
        for (Tuple t : rows) {
            result.add(new AttachmentResponse(t.get("id", UUID.class), t.get("attachment_type", String.class),
                    t.get("original_filename", String.class), t.get("content_type", String.class),
                    t.get("size_bytes") instanceof Number n ? n.longValue() : 0L,
                    toInstant(t.get("created_at")),
                    prefix + requestId + "/attachments/" + t.get("id", UUID.class) + "/download"));
        }
        return result;
    }

    private RequestRow loadRow(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM selling_requests WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SELLING_REQUEST_NOT_FOUND", "Selling request was not found.");
        }
        Tuple t = rows.get(0);
        return mapRequestRow(t);
    }

    private RequestRow mapRequestRow(Tuple t) {
        return new RequestRow(
                t.get("id", UUID.class), t.get("request_reference", String.class),
                t.get("customer_id", UUID.class), t.get("status", String.class),
                t.get("device_category", String.class), t.get("brand", String.class), t.get("model", String.class),
                t.get("variant", String.class), t.get("storage", String.class),
                t.get("purchase_year") == null ? null : ((Number) t.get("purchase_year")).intValue(),
                t.get("imei_serial", String.class), t.get("condition_checklist", String.class),
                t.get("accessories", String.class), t.get("customer_notes", String.class),
                t.get("visit_type", String.class), t.get("preferred_store_id", UUID.class),
                toInstant(t.get("preferred_start")), toInstant(t.get("preferred_end")),
                t.get("address_line1", String.class), t.get("address_line2", String.class),
                t.get("city", String.class), t.get("state", String.class), t.get("pincode", String.class),
                t.get("customer_name", String.class), t.get("customer_phone", String.class),
                t.get("customer_email", String.class), t.get("customer_visible_message", String.class),
                t.get("internal_notes", String.class), t.get("offer_amount", BigDecimal.class),
                t.get("offer_currency", String.class), t.get("offer_notes", String.class),
                toInstant(t.get("offer_made_at")), t.get("offer_made_by", UUID.class),
                t.get("customer_decision", String.class), toInstant(t.get("customer_decision_at")),
                t.get("customer_decision_note", String.class),
                t.get("offer_version") == null ? 0 : ((Number) t.get("offer_version")).intValue(),
                toInstant(t.get("inspection_started_at")), toInstant(t.get("inspection_completed_at")),
                t.get("inspected_by", UUID.class), t.get("inspection_result", String.class),
                t.get("inspection_findings", String.class), t.get("inspection_tests", String.class),
                t.get("inspection_photos", String.class), t.get("collected_by", UUID.class),
                toInstant(t.get("collected_at")), t.get("collection_receipt", String.class),
                t.get("rejection_reason", String.class), t.get("cancellation_reason", String.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private void appendCommonFilters(StringBuilder where, List<Object> params, String status, String query, Object unused) {
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(COALESCE(r.request_reference, '')) LIKE ? OR LOWER(COALESCE(r.customer_name, '')) LIKE ? OR LOWER(COALESCE(r.brand, '')) LIKE ? OR LOWER(COALESCE(r.model, '')) LIKE ?)");
            params.add(like); params.add(like); params.add(like); params.add(like);
        }
    }

    private String normalizeStatus(String status) {
        return status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String toJson(Object value, String fallback) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException ex) {
            return fallback;
        }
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

    private BigDecimal singleBigDecimal(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? BigDecimal.ZERO : (BigDecimal) c;
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private UUID safeUuid(String value) {
        try { return UUID.fromString(value); } catch (RuntimeException ex) { return null; }
    }

    private String maskImei(String imei) {
        if (imei == null || imei.isBlank()) return null;
        String trimmed = imei.trim();
        return trimmed.length() <= 4 ? "****" : "**** **** " + trimmed.substring(trimmed.length() - 4);
    }

    private Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Map<String, Object> value = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
            return value == null ? Map.of() : value;
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> value = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            return value == null ? List.of() : value;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private AppointmentResponse loadAppointmentSafe(UUID id) {
        try {
            return appointmentService.getByRequestInternal(id);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private Instant toInstantNow() { return Instant.now(); }

    private void insertHistory(UUID requestId, String from, String to, String visibleDescription,
                               String internalNote, UUID actorId, String actorRole) {
        em.createNativeQuery("""
                INSERT INTO selling_request_status_history (id, request_id, from_status, to_status,
                    customer_visible_description, internal_note, actor_id, actor_role, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, requestId).setParameter(3, from)
                .setParameter(4, to).setParameter(5, visibleDescription)
                .setParameter(6, blankToNull(internalNote)).setParameter(7, actorId)
                .setParameter(8, actorRole).executeUpdate();
    }

    private void insertAudit(UUID requestId, String action, UUID actorId, String actorRole, String details) {
        em.createNativeQuery("""
                INSERT INTO selling_request_audit_logs (id, request_id, action, actor_id, actor_role, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, requestId).setParameter(3, action)
                .setParameter(4, actorId).setParameter(5, actorRole).setParameter(6, blankToNull(details))
                .executeUpdate();
    }

    private void intakeAcquiredDevice(RequestRow row) {
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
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
        if (request.purchaseYear() != null && (request.purchaseYear() < 1990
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

    private record RequestRow(UUID id, String requestReference, UUID customerId, String status,
                              String deviceCategory, String brand, String model, String variant, String storage,
                              Integer purchaseYear, String imeiSerial, String conditionChecklist, String accessories,
                              String customerNotes, String visitType, UUID preferredStoreId, Instant preferredStart,
                              Instant preferredEnd, String addressLine1, String addressLine2, String city,
                              String state, String pincode, String customerName, String customerPhone,
                              String customerEmail, String customerVisibleMessage, String internalNotes,
                              BigDecimal offerAmount, String offerCurrency, String offerNotes, Instant offerMadeAt,
                              UUID offerMadeBy, String customerDecision, Instant customerDecisionAt,
                              String customerDecisionNote, int offerVersion, Instant inspectionStartedAt,
                              Instant inspectionCompletedAt, UUID inspectedBy, String inspectionResult,
                              String inspectionFindings, String inspectionTests, String inspectionPhotos,
                              UUID collectedBy, Instant collectedAt, String collectionReceipt,
                              String rejectionReason, String cancellationReason, Instant createdAt,
                              Instant updatedAt) {
    }
}
