package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.dto.request.CreateReturnRequest;
import com.revocart.supportnotification.dto.request.DecisionRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.ReturnItemRequest;
import com.revocart.supportnotification.dto.request.ReturnPolicyRequest;
import com.revocart.supportnotification.dto.request.SchedulePickupRequest;
import com.revocart.supportnotification.dto.response.InspectionResponse;
import com.revocart.supportnotification.dto.response.ReturnDetail;
import com.revocart.supportnotification.dto.response.ReturnItemResponse;
import com.revocart.supportnotification.dto.response.ReturnPolicyResponse;
import com.revocart.supportnotification.dto.response.ReturnSummary;
import com.revocart.supportnotification.service.NotificationService;

import com.revocart.supportnotification.client.OrderInternalClient;
import com.revocart.supportnotification.client.PaymentInternalClient;
import com.revocart.supportnotification.event.producer.OutboxService;
import com.revocart.supportnotification.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class ReturnsRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> METHODS = Set.of("STORE_HANDOVER", "HOME_PICKUP");
    private static final Set<String> INSPECTION_OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");
    private static final Set<String> TERMINAL = Set.of("REJECTED", "CANCELLED", "COMPLETED", "REFUNDED");

    private final EntityManager em;
    private final OrderInternalClient orderClient;
    private final PaymentInternalClient paymentClient;
    private final NotificationService notificationService;
    private final OutboxService outboxService;

    public ReturnsRepository(EntityManager em, OrderInternalClient orderClient,
                          PaymentInternalClient paymentClient, NotificationService notificationService,
                          OutboxService outboxService) {
        this.em = em;
        this.orderClient = orderClient;
        this.paymentClient = paymentClient;
        this.notificationService = notificationService;
        this.outboxService = outboxService;
    }

    @Transactional
    public ReturnPolicyResponse createPolicy(UUID actorId, ReturnPolicyRequest request) {
        validatePolicy(request);
        UUID categoryId = request.categoryId();
        Integer current = singleInt("SELECT COALESCE(MAX(version), 0) FROM return_policies WHERE category_id = ?",
                categoryId);
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        LocalDate effectiveFrom = parseDate(request.effectiveFrom());
        LocalDate effectiveTo = parseDate(request.effectiveTo());
        em.createNativeQuery("""
                INSERT INTO return_policies (id, category_id, version, effective_from, effective_to,
                    return_window_days, full_refund_allowed, partial_refund_allowed, restocking_fee_percent,
                    policy_text, active, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, categoryId).setParameter(3, version)
                .setParameter(4, effectiveFrom).setParameter(5, effectiveTo)
                .setParameter(6, request.returnWindowDays())
                .setParameter(7, request.fullRefundAllowed() == null || request.fullRefundAllowed())
                .setParameter(8, request.partialRefundAllowed() == null || request.partialRefundAllowed())
                .setParameter(9, request.restockingFeePercent() == null ? BigDecimal.ZERO : request.restockingFeePercent())
                .setParameter(10, request.policyText().trim()).setParameter(11, actorId).executeUpdate();
        return getPolicy(id);
    }

    @Transactional
    public ReturnPolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        getPolicy(policyId);
        em.createNativeQuery("UPDATE return_policies SET active = ? WHERE id = ?")
                .setParameter(1, active).setParameter(2, policyId).executeUpdate();
        return getPolicy(policyId);
    }

    @Transactional(readOnly = true)
    public List<ReturnPolicyResponse> listPolicies(UUID categoryId) {
        List<Tuple> rows;
        if (categoryId != null) {
            rows = queryTuples("SELECT * FROM return_policies WHERE category_id = ? ORDER BY version DESC", categoryId);
        } else {
            rows = queryTuples("SELECT * FROM return_policies ORDER BY category_id, version DESC");
        }
        List<ReturnPolicyResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapPolicy(t));
        return result;
    }

    @Transactional(readOnly = true)
    public ReturnPolicyResponse getPolicy(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM return_policies WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_POLICY_NOT_FOUND",
                    "Return policy was not found.");
        }
        return mapPolicy(rows.get(0));
    }

    @Transactional(readOnly = true)
    public ReturnPolicyResponse getEffectivePolicy(UUID categoryId, String date) {
        LocalDate effectiveDate = date == null || date.isBlank() ? LocalDate.now() : parseDate(date);
        PolicyRow policy = findPolicy(categoryId, effectiveDate);
        if (policy == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_POLICY_NOT_FOUND",
                    "No return policy is effective for this category and date.");
        }
        return toPolicyResponse(policy);
    }

    @Transactional
    public ReturnDetail createReturn(UUID userId, CreateReturnRequest request) {
        if (request == null || request.orderId() == null || request.reason() == null || request.reason().isBlank()
                || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Order, reason and at least one return item are required.");
        }
        String method = request.returnMethod() == null ? "" : request.returnMethod().trim().toUpperCase(Locale.ROOT);
        if (!METHODS.contains(method)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RETURN_METHOD",
                    "Return method must be STORE_HANDOVER or HOME_PICKUP.");
        }
        if ("HOME_PICKUP".equals(method) && isBlank(request.pickupAddress())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Pickup address is required for home pickup.");
        }
        Map<String, Object> order = orderClient.getOrder(request.orderId());
        if (!userId.toString().equalsIgnoreCase(String.valueOf(order.get("userId")))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        if (!"DELIVERED".equals(String.valueOf(order.get("status")))) {
            throw new ApiException(HttpStatus.CONFLICT, "RETURN_NOT_ALLOWED",
                    "Returns can be requested only after delivery.");
        }
        Map<UUID, Map<String, Object>> orderItems = new LinkedHashMap<>();
        Object rawItems = order.get("items");
        if (rawItems instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> item = (Map<String, Object>) map;
                    UUID id = parseUuid(item.get("id"));
                    if (id != null) {
                        orderItems.put(id, item);
                    }
                }
            }
        }
        Instant orderCreatedAt = toInstant(order.get("createdAt"));
        LocalDate orderDate = orderCreatedAt == null ? LocalDate.now()
                : orderCreatedAt.atZone(java.time.ZoneOffset.UTC).toLocalDate();
        UUID returnId = UUID.randomUUID();
        String returnReference = reference("RC-RET");
        PolicyRow headerPolicy = null;
        List<ReturnItemPlan> plans = new ArrayList<>();
        for (ReturnItemRequest requested : request.items()) {
            if (requested.orderItemId() == null
                    || requested.quantity() == null || requested.quantity() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid return item.");
            }
            Map<String, Object> orderItem = orderItems.get(requested.orderItemId());
            if (orderItem == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_ITEM_NOT_FOUND",
                        "Order item was not found in this order.");
            }
            int orderedQty = intValue(orderItem.get("quantity"));
            if (requested.quantity() > orderedQty) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RETURN_QUANTITY",
                        "Return quantity exceeds ordered quantity.");
            }
            Integer alreadyReturned = singleInt("""
                    SELECT COALESCE(SUM(ri.quantity), 0) FROM return_items ri
                    JOIN returns r ON r.id = ri.return_id
                    WHERE r.order_id = ? AND ri.order_item_id = ? AND r.status NOT IN ('REJECTED', 'CANCELLED')
                    """, request.orderId(), requested.orderItemId());
            if (alreadyReturned != null && alreadyReturned + requested.quantity() > orderedQty) {
                throw new ApiException(HttpStatus.CONFLICT, "RETURN_QUANTITY_EXCEEDED",
                        "Return quantity exceeds the remaining returnable quantity.");
            }
            UUID resolvedCategoryId = requested.categoryId();
            Object categoryValue = orderItem.get("category");
            if (resolvedCategoryId == null && categoryValue != null) {
                String categoryName = String.valueOf(categoryValue);
                if (!categoryName.isBlank() && !"null".equalsIgnoreCase(categoryName)) {
                    resolvedCategoryId = UUID.nameUUIDFromBytes(categoryName.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            PolicyRow policy = findPolicy(resolvedCategoryId, orderDate);
            if (policy == null && resolvedCategoryId != null) {
                policy = findPolicy(null, orderDate);
            }
            if (policy == null) {
                throw new ApiException(HttpStatus.CONFLICT, "RETURN_POLICY_NOT_FOUND",
                        "No return policy was effective on the order date for the item category.");
            }
            if (orderDate.plusDays(policy.returnWindowDays()).isBefore(LocalDate.now())) {
                throw new ApiException(HttpStatus.CONFLICT, "RETURN_WINDOW_EXPIRED",
                        "The return window for this item has expired.");
            }
            if (!policy.partialRefundAllowed() && requested.quantity() < orderedQty) {
                throw new ApiException(HttpStatus.CONFLICT, "PARTIAL_RETURN_NOT_ALLOWED",
                        "Partial return is not allowed by the policy.");
            }
            if (!policy.fullRefundAllowed() && requested.quantity() == orderedQty) {
                throw new ApiException(HttpStatus.CONFLICT, "FULL_RETURN_NOT_ALLOWED",
                        "Full return is not allowed by the policy.");
            }
            BigDecimal lineTotal = decimalValue(orderItem.get("lineTotal"));
            BigDecimal eligible = lineTotal.multiply(BigDecimal.valueOf(requested.quantity()))
                    .divide(BigDecimal.valueOf(orderedQty), 2, RoundingMode.HALF_UP);
            BigDecimal fee = eligible.multiply(policy.restockingFeePercent())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            BigDecimal refundAmount = eligible.subtract(fee).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            if (headerPolicy == null) {
                headerPolicy = policy;
            }
            plans.add(new ReturnItemPlan(UUID.randomUUID(), requested.orderItemId(),
                    parseUuid(orderItem.get("productId")), policy.categoryId(), requested.quantity(),
                    orderedQty, lineTotal, policy.id(), policy.version(), refundAmount));
        }
        em.createNativeQuery("""
                INSERT INTO returns (id, return_reference, order_id, order_number, user_id, status, return_method,
                    pickup_address, reason, policy_id, policy_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'REQUESTED', ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, returnId).setParameter(2, returnReference).setParameter(3, request.orderId())
                .setParameter(4, String.valueOf(order.get("orderNumber"))).setParameter(5, userId)
                .setParameter(6, method).setParameter(7, blankToNull(request.pickupAddress()))
                .setParameter(8, request.reason().trim()).setParameter(9, headerPolicy.id())
                .setParameter(10, headerPolicy.version()).executeUpdate();
        for (ReturnItemPlan plan : plans) {
            em.createNativeQuery("""
                    INSERT INTO return_items (id, return_id, order_item_id, product_id, category_id, quantity,
                        order_quantity, line_total, policy_id, policy_version, refund_amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, plan.id()).setParameter(2, returnId).setParameter(3, plan.orderItemId())
                    .setParameter(4, plan.productId()).setParameter(5, plan.categoryId())
                    .setParameter(6, plan.quantity()).setParameter(7, plan.orderQuantity())
                    .setParameter(8, plan.lineTotal()).setParameter(9, plan.policyId())
                    .setParameter(10, plan.policyVersion()).setParameter(11, plan.refundAmount())
                    .executeUpdate();
        }
        startReturnSaga(returnId, request.orderId(), userId);
        enqueueReturnOutbox("ReturnRequested", returnId, request.orderId(), "REQUESTED");
        notificationService.notifyBuyer(userId, "RETURNS", "RETURN_REQUESTED", "Return request received",
                "Your return request " + returnReference + " was received and is awaiting inspection.",
                "RETURN", returnId, false, null, null, "return-requested:" + returnId);
        return getReturn(returnId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listOwn(UUID userId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        Long total = singleLong("SELECT COUNT(*) FROM returns WHERE user_id = ?", userId);
        long totalElements = total == null ? 0 : total;
        List<Tuple> rows = queryTuples("SELECT * FROM returns WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                userId, safeSize, safePage * safeSize);
        List<ReturnSummary> content = new ArrayList<>();
        for (Tuple t : rows) content.add(mapSummary(t));
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAdmin(String status, UUID orderId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!isBlank(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (orderId != null) {
            where.append(" AND order_id = ?");
            params.add(orderId);
        }
        Long total = singleLong("SELECT COUNT(*) FROM returns" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<Tuple> rows = queryTuples(
                "SELECT * FROM returns" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageParams.toArray());
        List<ReturnSummary> content = new ArrayList<>();
        for (Tuple t : rows) content.add(mapSummary(t));
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public ReturnDetail getOwn(UUID userId, UUID returnId) {
        return getReturn(returnId, userId);
    }

    @Transactional(readOnly = true)
    public ReturnDetail getAdmin(UUID returnId) {
        return getReturn(returnId, null);
    }

    @Transactional
    public ReturnDetail cancelOwn(UUID userId, UUID returnId) {
        ReturnDetail current = getReturn(returnId, userId);
        if (!Set.of("REQUESTED", "PICKUP_SCHEDULED", "INSPECTION_PENDING").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "RETURN_NOT_CANCELLABLE",
                    "Return cannot be cancelled in status " + current.status() + ".");
        }
        em.createNativeQuery("UPDATE returns SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?")
                .setParameter(1, returnId).executeUpdate();
        updateReturnSaga(returnId, "CANCELLED", "CANCEL", null);
        enqueueReturnOutbox("ReturnCancelled", returnId, current.orderId(), "CANCELLED");
        return getReturn(returnId, userId);
    }

    @Transactional
    public ReturnDetail schedulePickup(UUID actorId, UUID returnId, SchedulePickupRequest request) {
        ReturnDetail current = getReturn(returnId, null);
        if (!Set.of("REQUESTED", "PICKUP_SCHEDULED").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_RETURN_TRANSITION",
                    "Pickup cannot be scheduled in status " + current.status() + ".");
        }
        if (request == null || request.pickupScheduledAt() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Pickup time is required.");
        }
        LocalDate pickupDate = request.pickupScheduledAt().toInstant()
                .atZone(java.time.ZoneOffset.UTC).toLocalDate();
        em.createNativeQuery("""
                UPDATE returns SET status = 'PICKUP_SCHEDULED', pickup_scheduled_at = ?, pickup_address = COALESCE(?, pickup_address),
                    updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, Timestamp.from(request.pickupScheduledAt().toInstant()))
                .setParameter(2, blankToNull(request.pickupAddress())).setParameter(3, returnId).executeUpdate();
        updateReturnSaga(returnId, "PICKUP_SCHEDULED", "SCHEDULE_PICKUP", null);
        enqueueReturnOutbox("ReturnPickupScheduled", returnId, current.orderId(), "PICKUP_SCHEDULED");
        notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_PICKUP_SCHEDULED",
                "Return pickup scheduled", "Pickup for return " + current.returnReference() + " is scheduled on "
                        + pickupDate + ".", "RETURN", returnId, false, null, null, "return-pickup:" + returnId + ":" + pickupDate);
        return getReturn(returnId, null);
    }

    @Transactional
    public ReturnDetail markReceived(UUID actorId, UUID returnId, String note) {
        ReturnDetail current = getReturn(returnId, null);
        if (!Set.of("REQUESTED", "PICKUP_SCHEDULED").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_RETURN_TRANSITION",
                    "Return cannot be marked received in status " + current.status() + ".");
        }
        em.createNativeQuery("UPDATE returns SET status = 'INSPECTION_PENDING', updated_at = NOW() WHERE id = ?")
                .setParameter(1, returnId).executeUpdate();
        updateReturnSaga(returnId, "INSPECTION_PENDING", "MARK_RECEIVED", null);
        enqueueReturnOutbox("ReturnReceived", returnId, current.orderId(), "INSPECTION_PENDING");
        return getReturn(returnId, null);
    }

    @Transactional
    public ReturnDetail inspect(UUID actorId, UUID returnId, InspectionRequest request) {
        ReturnDetail current = getReturn(returnId, null);
        if (!Set.of("INSPECTION_PENDING", "NEEDS_FURTHER_REVIEW").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_RETURN_TRANSITION",
                    "Return cannot be inspected in status " + current.status() + ".");
        }
        String outcome = request == null || request.outcome() == null ? ""
                : request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!INSPECTION_OUTCOMES.contains(outcome)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INSPECTION_OUTCOME",
                    "Outcome must be PASSED, FAILED or NEEDS_FURTHER_REVIEW.");
        }
        UUID inspectionId = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO return_inspections (id, return_id, inspector_id, outcome, notes, inspected_at)
                VALUES (?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, inspectionId).setParameter(2, returnId).setParameter(3, actorId)
                .setParameter(4, outcome).setParameter(5, blankToNull(request.notes())).executeUpdate();
        em.createNativeQuery("""
                UPDATE return_items SET inspection_result = ?, inspection_note = ? WHERE return_id = ?
                """)
                .setParameter(1, outcome).setParameter(2, blankToNull(request.notes()))
                .setParameter(3, returnId).executeUpdate();
        String newStatus = switch (outcome) {
            case "PASSED" -> "INSPECTION_PASSED";
            case "FAILED" -> "INSPECTION_FAILED";
            default -> "NEEDS_FURTHER_REVIEW";
        };
        em.createNativeQuery("UPDATE returns SET status = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, newStatus).setParameter(2, returnId).executeUpdate();
        updateReturnSaga(returnId, newStatus, "INSPECT", null);
        enqueueReturnOutbox("ReturnInspected", returnId, current.orderId(), newStatus);
        notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_INSPECTED",
                "Return inspection completed", "Inspection result for return " + current.returnReference()
                        + ": " + outcome + ".", "RETURN", returnId, false, null, null,
                "return-inspected:" + returnId + ":" + inspectionId);
        return getReturn(returnId, null);
    }

    @Transactional
    public ReturnDetail decide(UUID actorId, UUID returnId, DecisionRequest request) {
        ReturnDetail current = getReturn(returnId, null);
        String decision = request == null || request.decision() == null ? ""
                : request.decision().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("APPROVE", "REJECT").contains(decision)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RETURN_DECISION",
                    "Decision must be APPROVE or REJECT.");
        }
        if (!Set.of("INSPECTION_PASSED", "INSPECTION_FAILED", "NEEDS_FURTHER_REVIEW").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_RETURN_TRANSITION",
                    "Return decision cannot be made in status " + current.status() + ".");
        }
        if ("APPROVE".equals(decision)) {
            if (!"INSPECTION_PASSED".equals(current.status())) {
                throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_REQUIRED",
                        "Return can be approved only after a PASSED physical inspection.");
            }
            BigDecimal refundAmount = singleBigDecimal("SELECT COALESCE(SUM(refund_amount), 0) FROM return_items WHERE return_id = ?",
                    returnId);
            if (refundAmount == null) {
                refundAmount = BigDecimal.ZERO;
            }
            em.createNativeQuery("""
                    INSERT INTO return_refunds (id, return_id, amount, status, requested_at)
                    VALUES (?, ?, ?, 'PENDING', NOW())
                    ON CONFLICT (return_id) DO UPDATE SET amount = EXCLUDED.amount
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, returnId)
                    .setParameter(3, refundAmount.setScale(2, RoundingMode.HALF_UP)).executeUpdate();
            em.createNativeQuery("UPDATE returns SET status = 'APPROVED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, returnId).executeUpdate();
            updateReturnSaga(returnId, "APPROVED", "DECIDE", null);
            enqueueReturnOutbox("ReturnApproved", returnId, current.orderId(), "APPROVED");
            notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_APPROVED",
                    "Return approved", "Your return " + current.returnReference() + " was approved. Refund amount: "
                            + refundAmount + ".", "RETURN", returnId, false, null, null, "return-approved:" + returnId);
        } else {
            if (current.refund() != null && "COMPLETED".equals(current.refund().get("status"))) {
                throw new ApiException(HttpStatus.CONFLICT, "REFUND_ALREADY_COMPLETED",
                        "Return cannot be rejected after refund completion.");
            }
            em.createNativeQuery("UPDATE returns SET status = 'REJECTED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, returnId).executeUpdate();
            updateReturnSaga(returnId, "REJECTED", "DECIDE", null);
            enqueueReturnOutbox("ReturnRejected", returnId, current.orderId(), "REJECTED");
            notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_REJECTED",
                    "Return rejected", "Your return " + current.returnReference() + " was rejected after inspection.",
                    "RETURN", returnId, false, null, null, "return-rejected:" + returnId);
        }
        return getReturn(returnId, null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public ReturnDetail processRefund(UUID actorId, UUID returnId) {
        ReturnDetail current = getReturn(returnId, null);
        if (!Set.of("APPROVED", "REFUND_PROCESSING").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_READY",
                    "Return must be approved before refund processing.");
        }
        List<Tuple> refundRows = queryTuples("SELECT * FROM return_refunds WHERE return_id = ?", returnId);
        List<Map<String, Object>> refundMaps = new ArrayList<>();
        for (Tuple t : refundRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.get("id", UUID.class));
            row.put("paymentId", t.get("payment_id", UUID.class));
            row.put("refundId", t.get("refund_id", UUID.class));
            row.put("refundReference", t.get("refund_reference", String.class));
            row.put("amount", t.get("amount", BigDecimal.class));
            row.put("status", t.get("status", String.class));
            row.put("failureReason", t.get("failure_reason", String.class));
            row.put("requestedAt", toInstant(t.get("requested_at")));
            row.put("completedAt", toInstant(t.get("completed_at")));
            refundMaps.add(row);
        }
        if (refundMaps.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_FOUND",
                    "No refund record exists for this return.");
        }
        Map<String, Object> refundRow = refundMaps.get(0);
        String existingStatus = String.valueOf(refundRow.get("status"));
        if ("COMPLETED".equals(existingStatus)) {
            return current;
        }
        BigDecimal amount = decimalValue(refundRow.get("amount"));
        updateReturnSaga(returnId, "REFUND_PROCESSING", "REFUND", null);
        enqueueReturnOutbox("ReturnRefundProcessing", returnId, current.orderId(), "REFUND_PROCESSING");
        try {
            Map<String, Object> response = paymentClient.createRefund(parseUuid(refundRow.get("paymentId")),
                    current.orderId(), amount, "Return " + current.returnReference(),
                    "return:" + returnId, actorId);
            UUID paymentId = parseUuid(response.get("paymentId"));
            UUID refundId = parseUuid(response.get("id"));
            String refundReference = response.get("refundReference") == null ? null
                    : String.valueOf(response.get("refundReference"));
            String status = response.get("status") == null ? "PROCESSING"
                    : String.valueOf(response.get("status")).toUpperCase(Locale.ROOT);
            String completed = "COMPLETED".equals(status) ? "COMPLETED" : "PROCESSING";
            em.createNativeQuery("""
                    UPDATE return_refunds SET payment_id = ?, refund_id = ?, refund_reference = ?, status = ?,
                        completed_at = CASE WHEN ? = 'COMPLETED' THEN NOW() ELSE completed_at END
                    WHERE return_id = ?
                    """)
                    .setParameter(1, paymentId).setParameter(2, refundId).setParameter(3, refundReference)
                    .setParameter(4, completed).setParameter(5, completed).setParameter(6, returnId)
                    .executeUpdate();
            em.createNativeQuery("""
                    UPDATE returns SET status = ?, updated_at = NOW() WHERE id = ?
                    """)
                    .setParameter(1, "COMPLETED".equals(completed) ? "COMPLETED" : "REFUND_PROCESSING")
                    .setParameter(2, returnId).executeUpdate();
            updateReturnSaga(returnId, "COMPLETED".equals(completed) ? "COMPLETED" : "REFUND_PROCESSING",
                    "REFUND", null);
            if ("COMPLETED".equals(completed)) {
                enqueueReturnOutbox("ReturnRefunded", returnId, current.orderId(), "COMPLETED",
                        Map.of("amount", amount.toPlainString()));
                notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_REFUNDED",
                        "Return refund completed", "Refund of " + amount + " for return "
                                + current.returnReference() + " is completed.", "RETURN", returnId, true,
                        null, null, "return-refunded:" + returnId);
            }
        } catch (RuntimeException ex) {
            em.createNativeQuery("""
                    UPDATE return_refunds SET status = 'FAILED', failure_reason = ?
                    WHERE return_id = ?
                    """)
                    .setParameter(1, "Payment refund request failed.").setParameter(2, returnId)
                    .executeUpdate();
            updateReturnSaga(returnId, "FAILED", "REFUND", "Payment refund request failed.");
            enqueueReturnOutbox("ReturnRefundFailed", returnId, current.orderId(), "FAILED",
                    Map.of("reason", "Payment refund request failed."));
            throw ex;
        }
        return getReturn(returnId, null);
    }

    @Transactional
    public boolean applyPaymentRefundCompleted(UUID refundId) {
        if (refundId == null) {
            return false;
        }
        List<Tuple> rows = queryTuples("""
                SELECT rr.id AS refund_row_id, rr.amount, rr.status AS refund_status,
                       r.id AS return_id, r.order_id, r.user_id, r.return_reference
                FROM return_refunds rr
                JOIN returns r ON r.id = rr.return_id
                WHERE rr.refund_id = ?
                """, refundId);
        if (rows.isEmpty()) {
            return false;
        }
        Tuple row = rows.get(0);
        if ("COMPLETED".equals(row.get("refund_status", String.class))) {
            return true;
        }
        UUID refundRowId = row.get("refund_row_id", UUID.class);
        UUID returnId = row.get("return_id", UUID.class);
        UUID orderId = row.get("order_id", UUID.class);
        UUID userId = row.get("user_id", UUID.class);
        String returnReference = row.get("return_reference", String.class);
        BigDecimal amount = decimalValue(row.get("amount"));
        int changed = em.createNativeQuery("""
                UPDATE return_refunds
                SET status = 'COMPLETED', failure_reason = NULL, completed_at = COALESCE(completed_at, NOW())
                WHERE id = ? AND status = 'PROCESSING'
                """)
                .setParameter(1, refundRowId)
                .executeUpdate();
        if (changed == 0) {
            return true;
        }
        em.createNativeQuery("""
                UPDATE returns SET status = 'COMPLETED', updated_at = NOW()
                WHERE id = ? AND status = 'REFUND_PROCESSING'
                """)
                .setParameter(1, returnId)
                .executeUpdate();
        updateReturnSaga(returnId, "COMPLETED", "REFUND", null);
        enqueueReturnOutbox("ReturnRefunded", returnId, orderId, "COMPLETED",
                Map.of("amount", amount.toPlainString()));
        notificationService.notifyBuyer(userId, "RETURNS", "RETURN_REFUNDED",
                "Return refund completed", "Refund of " + amount + " for return "
                        + returnReference + " is completed.", "RETURN", returnId, true,
                null, null, "return-refunded:" + returnId);
        return true;
    }

    private ReturnDetail getReturn(UUID returnId, UUID ownerFilter) {
        List<Tuple> rows = queryTuples("SELECT * FROM returns WHERE id = ?", returnId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return was not found.");
        }
        Tuple t = rows.get(0);
        ReturnDetail detail = mapDetail(t);
        if (ownerFilter != null && !detail.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return was not found.");
        }
        List<Tuple> itemRows = queryTuples("SELECT * FROM return_items WHERE return_id = ? ORDER BY id", returnId);
        List<ReturnItemResponse> items = new ArrayList<>();
        for (Tuple ir : itemRows) {
            items.add(new ReturnItemResponse(
                    ir.get("id", UUID.class), ir.get("order_item_id", UUID.class),
                    ir.get("product_id", UUID.class), ir.get("category_id", UUID.class),
                    ((Number) ir.get("quantity")).intValue(), ((Number) ir.get("order_quantity")).intValue(),
                    ir.get("line_total", BigDecimal.class), ir.get("policy_id", UUID.class),
                    ((Number) ir.get("policy_version")).intValue(),
                    ir.get("inspection_result", String.class), ir.get("inspection_note", String.class),
                    ir.get("refund_amount", BigDecimal.class)));
        }
        List<Tuple> inspRows = queryTuples("SELECT * FROM return_inspections WHERE return_id = ? ORDER BY inspected_at DESC",
                returnId);
        List<InspectionResponse> inspections = new ArrayList<>();
        for (Tuple ir : inspRows) {
            inspections.add(new InspectionResponse(
                    ir.get("id", UUID.class), ir.get("inspector_id", UUID.class),
                    ir.get("outcome", String.class), ir.get("notes", String.class),
                    toInstant(ir.get("inspected_at"))));
        }
        List<Tuple> refundRows = queryTuples("SELECT * FROM return_refunds WHERE return_id = ?", returnId);
        List<Map<String, Object>> refunds = new ArrayList<>();
        for (Tuple ir : refundRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", ir.get("id", UUID.class));
            row.put("paymentId", ir.get("payment_id", UUID.class));
            row.put("refundId", ir.get("refund_id", UUID.class));
            row.put("refundReference", ir.get("refund_reference", String.class));
            row.put("amount", ir.get("amount", BigDecimal.class));
            row.put("status", ir.get("status", String.class));
            row.put("failureReason", ir.get("failure_reason", String.class));
            row.put("requestedAt", toInstant(ir.get("requested_at")));
            row.put("completedAt", toInstant(ir.get("completed_at")));
            refunds.add(row);
        }
        return new ReturnDetail(detail.id(), detail.returnReference(), detail.orderId(), detail.orderNumber(),
                detail.userId(), detail.status(), detail.returnMethod(), detail.pickupAddress(),
                detail.pickupScheduledAt(), detail.reason(), detail.policyId(), detail.policyVersion(),
                detail.createdAt(), detail.updatedAt(), items, inspections,
                refunds.isEmpty() ? null : refunds.get(0));
    }

    private void startReturnSaga(UUID returnId, UUID orderId, UUID userId) {
        em.createNativeQuery("""
                INSERT INTO return_saga (id, return_id, order_id, user_id, status, current_step,
                                         compensation_status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'REQUESTED', 'CREATE_RETURN', 'NONE', NOW(), NOW())
                """)
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, returnId)
                .setParameter(3, orderId)
                .setParameter(4, userId)
                .executeUpdate();
    }

    private void updateReturnSaga(UUID returnId, String status, String step, String failureReason) {
        em.createNativeQuery("""
                UPDATE return_saga
                SET status = ?, current_step = ?, failure_reason = ?, updated_at = NOW()
                WHERE return_id = ?
                """)
                .setParameter(1, status)
                .setParameter(2, step)
                .setParameter(3, failureReason)
                .setParameter(4, returnId)
                .executeUpdate();
    }

    private void enqueueReturnOutbox(String eventType, UUID returnId, UUID orderId, String status) {
        enqueueReturnOutbox(eventType, returnId, orderId, status, Map.of());
    }

    private void enqueueReturnOutbox(String eventType, UUID returnId, UUID orderId, String status,
                                     Map<String, Object> extraFields) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("returnId", returnId.toString());
        payload.put("orderId", orderId.toString());
        payload.put("status", status);
        payload.putAll(extraFields);
        outboxService.enqueue(OutboxService.TOPIC_RETURNS, eventType, returnId.toString(), payload);
    }

    private PolicyRow findPolicy(UUID categoryId, LocalDate date) {
        String sql = categoryId == null
                ? """
                SELECT * FROM return_policies
                WHERE active = TRUE AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC, version DESC LIMIT 1
                """
                : """
                SELECT * FROM return_policies
                WHERE category_id = ? AND active = TRUE AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC, version DESC LIMIT 1
                """;
        List<Tuple> rows = categoryId == null
                ? queryTuples(sql, date, date)
                : queryTuples(sql, categoryId, date, date);
        if (rows.isEmpty()) return null;
        return mapPolicyRow(rows.get(0));
    }

    private PolicyRow mapPolicyRow(Tuple t) {
        Object ef = t.get("effective_from");
        Object et = t.get("effective_to");
        LocalDate effFrom = ef instanceof LocalDate ld ? ld : ef instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        LocalDate effTo = et instanceof LocalDate ld ? ld : et instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        return new PolicyRow(t.get("id", UUID.class), t.get("category_id", UUID.class),
                ((Number) t.get("version")).intValue(), effFrom, effTo,
                ((Number) t.get("return_window_days")).intValue(),
                Boolean.TRUE.equals(t.get("full_refund_allowed")),
                Boolean.TRUE.equals(t.get("partial_refund_allowed")),
                t.get("restocking_fee_percent", BigDecimal.class),
                t.get("policy_text", String.class), Boolean.TRUE.equals(t.get("active")),
                t.get("created_by", UUID.class), toInstant(t.get("created_at")));
    }

    private ReturnPolicyResponse mapPolicy(Tuple t) {
        return toPolicyResponse(mapPolicyRow(t));
    }

    private ReturnPolicyResponse toPolicyResponse(PolicyRow row) {
        return new ReturnPolicyResponse(row.id(), row.categoryId(), row.version(), row.effectiveFrom(),
                row.effectiveTo(), row.returnWindowDays(), row.fullRefundAllowed(), row.partialRefundAllowed(),
                row.restockingFeePercent(), row.policyText(), row.active(), row.createdBy(), row.createdAt());
    }

    private ReturnSummary mapSummary(Tuple t) {
        return new ReturnSummary(t.get("id", UUID.class), t.get("return_reference", String.class),
                t.get("order_id", UUID.class), t.get("order_number", String.class),
                t.get("user_id", UUID.class), t.get("status", String.class),
                t.get("return_method", String.class), t.get("reason", String.class),
                toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private ReturnDetail mapDetail(Tuple t) {
        Object pv = t.get("policy_version");
        Integer policyVersion = pv == null ? null : ((Number) pv).intValue();
        return new ReturnDetail(t.get("id", UUID.class), t.get("return_reference", String.class),
                t.get("order_id", UUID.class), t.get("order_number", String.class),
                t.get("user_id", UUID.class), t.get("status", String.class),
                t.get("return_method", String.class), t.get("pickup_address", String.class),
                toInstant(t.get("pickup_scheduled_at")), t.get("reason", String.class),
                t.get("policy_id", UUID.class), policyVersion, toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")), List.of(), List.of(), null);
    }

    private Map<String, Object> page(Object content, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", total);
        result.put("totalPages", totalPages);
        result.put("first", page == 0);
        result.put("last", totalPages == 0 || page >= totalPages - 1);
        return result;
    }

    private void validatePolicy(ReturnPolicyRequest request) {
        if (request == null || request.categoryId() == null || request.returnWindowDays() == null
                || request.returnWindowDays() <= 0 || request.effectiveFrom() == null
                || request.policyText() == null || request.policyText().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Category, effective date, positive return window and policy text are required.");
        }
        if (request.restockingFeePercent() != null
                && (request.restockingFeePercent().compareTo(BigDecimal.ZERO) < 0
                || request.restockingFeePercent().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Restocking fee percent must be between 0 and 100.");
        }
        LocalDate from = parseDate(request.effectiveFrom());
        LocalDate to = parseDate(request.effectiveTo());
        if (to != null && to.isBefore(from)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Policy effective-to date cannot be before effective-from date.");
        }
    }

    private LocalDate parseDate(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must use ISO yyyy-MM-dd format.");
        }
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private UUID parseUuid(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(value));
    }

    private Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        try {
            return OffsetDateTime.parse(String.valueOf(value)).toInstant();
        } catch (RuntimeException ex) {
            try {
                return Instant.parse(String.valueOf(value));
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private int singleInt(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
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
        if (c == null) return BigDecimal.ZERO;
        if (c instanceof BigDecimal bd) return bd;
        return new BigDecimal(String.valueOf(c));
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private record PolicyRow(UUID id, UUID categoryId, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                             int returnWindowDays, boolean fullRefundAllowed, boolean partialRefundAllowed,
                             BigDecimal restockingFeePercent, String policyText, boolean active, UUID createdBy,
                             Instant createdAt) {
    }

    private record ReturnItemPlan(UUID id, UUID orderItemId, UUID productId, UUID categoryId, int quantity,
                                  int orderQuantity, BigDecimal lineTotal, UUID policyId, int policyVersion,
                                  BigDecimal refundAmount) {
    }
}
