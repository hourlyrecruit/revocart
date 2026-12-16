package com.revocart.supportnotification.service;

import com.revocart.supportnotification.client.OrderInternalClient;
import com.revocart.supportnotification.client.PaymentInternalClient;
import com.revocart.supportnotification.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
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

@Service
public class ReturnsService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> METHODS = Set.of("STORE_HANDOVER", "HOME_PICKUP");
    private static final Set<String> INSPECTION_OUTCOMES = Set.of("PASSED", "FAILED", "NEEDS_FURTHER_REVIEW");
    private static final Set<String> TERMINAL = Set.of("REJECTED", "CANCELLED", "COMPLETED", "REFUNDED");

    private final JdbcTemplate jdbc;
    private final OrderInternalClient orderClient;
    private final PaymentInternalClient paymentClient;
    private final NotificationService notificationService;

    public ReturnsService(JdbcTemplate jdbc, OrderInternalClient orderClient,
                          PaymentInternalClient paymentClient, NotificationService notificationService) {
        this.jdbc = jdbc;
        this.orderClient = orderClient;
        this.paymentClient = paymentClient;
        this.notificationService = notificationService;
    }

    @Transactional
    public ReturnPolicyResponse createPolicy(UUID actorId, ReturnPolicyRequest request) {
        validatePolicy(request);
        UUID categoryId = request.categoryId();
        Integer current = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) FROM return_policies WHERE category_id = ?",
                Integer.class, categoryId);
        int version = (current == null ? 0 : current) + 1;
        UUID id = UUID.randomUUID();
        LocalDate effectiveFrom = parseDate(request.effectiveFrom());
        LocalDate effectiveTo = parseDate(request.effectiveTo());
        jdbc.update("""
                INSERT INTO return_policies (id, category_id, version, effective_from, effective_to,
                    return_window_days, full_refund_allowed, partial_refund_allowed, restocking_fee_percent,
                    policy_text, active, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, NOW())
                """, id, categoryId, version, effectiveFrom, effectiveTo, request.returnWindowDays(),
                request.fullRefundAllowed() == null || request.fullRefundAllowed(),
                request.partialRefundAllowed() == null || request.partialRefundAllowed(),
                request.restockingFeePercent() == null ? BigDecimal.ZERO : request.restockingFeePercent(),
                request.policyText().trim(), actorId);
        return getPolicy(id);
    }

    @Transactional
    public ReturnPolicyResponse setPolicyActive(UUID actorId, UUID policyId, boolean active) {
        getPolicy(policyId);
        jdbc.update("UPDATE return_policies SET active = ? WHERE id = ?", active, policyId);
        return getPolicy(policyId);
    }

    @Transactional(readOnly = true)
    public List<ReturnPolicyResponse> listPolicies(UUID categoryId) {
        if (categoryId != null) {
            return jdbc.query("""
                    SELECT * FROM return_policies WHERE category_id = ? ORDER BY version DESC
                    """, (rs, n) -> mapPolicy(rs), categoryId);
        }
        return jdbc.query("SELECT * FROM return_policies ORDER BY category_id, version DESC",
                (rs, n) -> mapPolicy(rs));
    }

    @Transactional(readOnly = true)
    public ReturnPolicyResponse getPolicy(UUID id) {
        List<ReturnPolicyResponse> rows = jdbc.query("SELECT * FROM return_policies WHERE id = ?",
                (rs, n) -> mapPolicy(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_POLICY_NOT_FOUND",
                    "Return policy was not found.");
        }
        return rows.get(0);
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
        for (ItemRequest requested : request.items()) {
            if (requested.orderItemId() == null || requested.categoryId() == null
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
            Integer alreadyReturned = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(ri.quantity), 0) FROM return_items ri
                    JOIN returns r ON r.id = ri.return_id
                    WHERE r.order_id = ? AND ri.order_item_id = ? AND r.status NOT IN ('REJECTED', 'CANCELLED')
                    """, Integer.class, request.orderId(), requested.orderItemId());
            if (alreadyReturned != null && alreadyReturned + requested.quantity() > orderedQty) {
                throw new ApiException(HttpStatus.CONFLICT, "RETURN_QUANTITY_EXCEEDED",
                        "Return quantity exceeds the remaining returnable quantity.");
            }
            PolicyRow policy = findPolicy(requested.categoryId(), orderDate);
            if (policy == null) {
                throw new ApiException(HttpStatus.CONFLICT, "RETURN_POLICY_NOT_FOUND",
                        "No return policy was effective on the order date for the item category.");
            }
            if (policy.effectiveFrom().plusDays(policy.returnWindowDays()).isBefore(LocalDate.now())) {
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
                    parseUuid(orderItem.get("productId")), requested.categoryId(), requested.quantity(),
                    orderedQty, lineTotal, policy.id(), policy.version(), refundAmount));
        }
        jdbc.update("""
                INSERT INTO returns (id, return_reference, order_id, order_number, user_id, status, return_method,
                    pickup_address, reason, policy_id, policy_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'REQUESTED', ?, ?, ?, ?, ?, NOW(), NOW())
                """, returnId, returnReference, request.orderId(), String.valueOf(order.get("orderNumber")),
                userId, method, blankToNull(request.pickupAddress()), request.reason().trim(),
                headerPolicy.id(), headerPolicy.version());
        for (ReturnItemPlan plan : plans) {
            jdbc.update("""
                    INSERT INTO return_items (id, return_id, order_item_id, product_id, category_id, quantity,
                        order_quantity, line_total, policy_id, policy_version, refund_amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, plan.id(), returnId, plan.orderItemId(), plan.productId(), plan.categoryId(),
                    plan.quantity(), plan.orderQuantity(), plan.lineTotal(), plan.policyId(), plan.policyVersion(),
                    plan.refundAmount());
        }
        notificationService.notifyBuyer(userId, "RETURNS", "RETURN_REQUESTED", "Return request received",
                "Your return request " + returnReference + " was received and is awaiting inspection.",
                "RETURN", returnId, false, null, null, "return-requested:" + returnId);
        return getReturn(returnId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listOwn(UUID userId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM returns WHERE user_id = ?", Long.class, userId);
        long totalElements = total == null ? 0 : total;
        List<ReturnSummary> content = jdbc.query("""
                SELECT * FROM returns WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, (rs, n) -> mapSummary(rs), userId, safeSize, safePage * safeSize);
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
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM returns" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<ReturnSummary> content = jdbc.query(
                "SELECT * FROM returns" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapSummary(rs), pageParams.toArray());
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
        jdbc.update("UPDATE returns SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?", returnId);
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
        jdbc.update("""
                UPDATE returns SET status = 'PICKUP_SCHEDULED', pickup_scheduled_at = ?, pickup_address = COALESCE(?, pickup_address),
                    updated_at = NOW() WHERE id = ?
                """, Timestamp.from(request.pickupScheduledAt().toInstant()), blankToNull(request.pickupAddress()),
                returnId);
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
        jdbc.update("UPDATE returns SET status = 'INSPECTION_PENDING', updated_at = NOW() WHERE id = ?", returnId);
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
        jdbc.update("""
                INSERT INTO return_inspections (id, return_id, inspector_id, outcome, notes, inspected_at)
                VALUES (?, ?, ?, ?, ?, NOW())
                """, inspectionId, returnId, actorId, outcome, blankToNull(request.notes()));
        jdbc.update("""
                UPDATE return_items SET inspection_result = ?, inspection_note = ? WHERE return_id = ?
                """, outcome, blankToNull(request.notes()), returnId);
        String newStatus = switch (outcome) {
            case "PASSED" -> "INSPECTION_PASSED";
            case "FAILED" -> "INSPECTION_FAILED";
            default -> "NEEDS_FURTHER_REVIEW";
        };
        jdbc.update("UPDATE returns SET status = ?, updated_at = NOW() WHERE id = ?", newStatus, returnId);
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
            BigDecimal refundAmount = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(refund_amount), 0) FROM return_items WHERE return_id = ?",
                    BigDecimal.class, returnId);
            if (refundAmount == null) {
                refundAmount = BigDecimal.ZERO;
            }
            jdbc.update("""
                    INSERT INTO return_refunds (id, return_id, amount, status, requested_at)
                    VALUES (?, ?, ?, 'PENDING', NOW())
                    ON CONFLICT (return_id) DO UPDATE SET amount = EXCLUDED.amount
                    """, UUID.randomUUID(), returnId, refundAmount.setScale(2, RoundingMode.HALF_UP));
            jdbc.update("UPDATE returns SET status = 'APPROVED', updated_at = NOW() WHERE id = ?", returnId);
            notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_APPROVED",
                    "Return approved", "Your return " + current.returnReference() + " was approved. Refund amount: "
                            + refundAmount + ".", "RETURN", returnId, false, null, null, "return-approved:" + returnId);
        } else {
            if (current.refund() != null && "COMPLETED".equals(current.refund().get("status"))) {
                throw new ApiException(HttpStatus.CONFLICT, "REFUND_ALREADY_COMPLETED",
                        "Return cannot be rejected after refund completion.");
            }
            jdbc.update("UPDATE returns SET status = 'REJECTED', updated_at = NOW() WHERE id = ?", returnId);
            notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_REJECTED",
                    "Return rejected", "Your return " + current.returnReference() + " was rejected after inspection.",
                    "RETURN", returnId, false, null, null, "return-rejected:" + returnId);
        }
        return getReturn(returnId, null);
    }

    public ReturnDetail processRefund(UUID actorId, UUID returnId) {
        ReturnDetail current = getReturn(returnId, null);
        if (!Set.of("APPROVED", "REFUND_PROCESSING").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_READY",
                    "Return must be approved before refund processing.");
        }
        List<Map<String, Object>> refundRows = jdbc.queryForList(
                "SELECT * FROM return_refunds WHERE return_id = ?", returnId);
        if (refundRows.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_NOT_FOUND",
                    "No refund record exists for this return.");
        }
        Map<String, Object> refundRow = refundRows.get(0);
        String existingStatus = String.valueOf(refundRow.get("status"));
        if ("COMPLETED".equals(existingStatus)) {
            return current;
        }
        BigDecimal amount = decimalValue(refundRow.get("amount"));
        try {
            Map<String, Object> response = paymentClient.createRefund(parseUuid(refundRow.get("payment_id")),
                    current.orderId(), amount, "Return " + current.returnReference(),
                    "return:" + returnId, actorId);
            UUID paymentId = parseUuid(response.get("paymentId"));
            UUID refundId = parseUuid(response.get("id"));
            String refundReference = response.get("refundReference") == null ? null
                    : String.valueOf(response.get("refundReference"));
            String status = response.get("status") == null ? "PROCESSING"
                    : String.valueOf(response.get("status")).toUpperCase(Locale.ROOT);
            String completed = "COMPLETED".equals(status) ? "COMPLETED" : "PROCESSING";
            jdbc.update("""
                    UPDATE return_refunds SET payment_id = ?, refund_id = ?, refund_reference = ?, status = ?,
                        completed_at = CASE WHEN ? = 'COMPLETED' THEN NOW() ELSE completed_at END
                    WHERE return_id = ?
                    """, paymentId, refundId, refundReference, completed, completed, returnId);
            jdbc.update("""
                    UPDATE returns SET status = ?, updated_at = NOW() WHERE id = ?
                    """, "COMPLETED".equals(completed) ? "COMPLETED" : "REFUND_PROCESSING", returnId);
            if ("COMPLETED".equals(completed)) {
                notificationService.notifyBuyer(current.userId(), "RETURNS", "RETURN_REFUNDED",
                        "Return refund completed", "Refund of " + amount + " for return "
                                + current.returnReference() + " is completed.", "RETURN", returnId, true,
                        null, null, "return-refunded:" + returnId);
            }
        } catch (RuntimeException ex) {
            jdbc.update("""
                    UPDATE return_refunds SET status = 'FAILED', failure_reason = ?
                    WHERE return_id = ?
                    """, "Payment refund request failed.", returnId);
            jdbc.update("UPDATE returns SET updated_at = NOW() WHERE id = ?", returnId);
            throw ex;
        }
        return getReturn(returnId, null);
    }

    private ReturnDetail getReturn(UUID returnId, UUID ownerFilter) {
        List<ReturnDetail> rows = jdbc.query("SELECT * FROM returns WHERE id = ?",
                (rs, n) -> mapDetail(rs), returnId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return was not found.");
        }
        ReturnDetail detail = rows.get(0);
        if (ownerFilter != null && !detail.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return was not found.");
        }
        List<ReturnItemResponse> items = jdbc.query("""
                SELECT * FROM return_items WHERE return_id = ? ORDER BY id
                """, (rs, n) -> new ReturnItemResponse(
                rs.getObject("id", UUID.class), rs.getObject("order_item_id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getInt("quantity"), rs.getInt("order_quantity"), rs.getBigDecimal("line_total"),
                rs.getObject("policy_id", UUID.class), rs.getInt("policy_version"),
                rs.getString("inspection_result"), rs.getString("inspection_note"),
                rs.getBigDecimal("refund_amount")), returnId);
        List<InspectionResponse> inspections = jdbc.query("""
                SELECT * FROM return_inspections WHERE return_id = ? ORDER BY inspected_at DESC
                """, (rs, n) -> new InspectionResponse(
                rs.getObject("id", UUID.class), rs.getObject("inspector_id", UUID.class),
                rs.getString("outcome"), rs.getString("notes"),
                toInstant(rs.getTimestamp("inspected_at"))), returnId);
        List<Map<String, Object>> refunds = jdbc.query("""
                SELECT * FROM return_refunds WHERE return_id = ?
                """, (rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getObject("id", UUID.class));
            row.put("paymentId", rs.getObject("payment_id", UUID.class));
            row.put("refundId", rs.getObject("refund_id", UUID.class));
            row.put("refundReference", rs.getString("refund_reference"));
            row.put("amount", rs.getBigDecimal("amount"));
            row.put("status", rs.getString("status"));
            row.put("failureReason", rs.getString("failure_reason"));
            row.put("requestedAt", toInstant(rs.getTimestamp("requested_at")));
            row.put("completedAt", toInstant(rs.getTimestamp("completed_at")));
            return row;
        }, returnId);
        return new ReturnDetail(detail.id(), detail.returnReference(), detail.orderId(), detail.orderNumber(),
                detail.userId(), detail.status(), detail.returnMethod(), detail.pickupAddress(),
                detail.pickupScheduledAt(), detail.reason(), detail.policyId(), detail.policyVersion(),
                detail.createdAt(), detail.updatedAt(), items, inspections,
                refunds.isEmpty() ? null : refunds.get(0));
    }

    private PolicyRow findPolicy(UUID categoryId, LocalDate date) {
        List<PolicyRow> rows = jdbc.query("""
                SELECT * FROM return_policies
                WHERE category_id = ? AND active = TRUE AND effective_from <= ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC, version DESC LIMIT 1
                """, (rs, n) -> mapPolicyRow(rs), categoryId, date, date);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private PolicyRow mapPolicyRow(ResultSet rs) throws SQLException {
        return new PolicyRow(rs.getObject("id", UUID.class), rs.getObject("category_id", UUID.class),
                rs.getInt("version"), rs.getObject("effective_from", LocalDate.class),
                rs.getObject("effective_to", LocalDate.class), rs.getInt("return_window_days"),
                rs.getBoolean("full_refund_allowed"), rs.getBoolean("partial_refund_allowed"),
                rs.getBigDecimal("restocking_fee_percent"), rs.getString("policy_text"),
                rs.getBoolean("active"), rs.getObject("created_by", UUID.class),
                toInstant(rs.getTimestamp("created_at")));
    }

    private ReturnPolicyResponse mapPolicy(ResultSet rs) throws SQLException {
        return toPolicyResponse(mapPolicyRow(rs));
    }

    private ReturnPolicyResponse toPolicyResponse(PolicyRow row) {
        return new ReturnPolicyResponse(row.id(), row.categoryId(), row.version(), row.effectiveFrom(),
                row.effectiveTo(), row.returnWindowDays(), row.fullRefundAllowed(), row.partialRefundAllowed(),
                row.restockingFeePercent(), row.policyText(), row.active(), row.createdBy(), row.createdAt());
    }

    private ReturnSummary mapSummary(ResultSet rs) throws SQLException {
        return new ReturnSummary(rs.getObject("id", UUID.class), rs.getString("return_reference"),
                rs.getObject("order_id", UUID.class), rs.getString("order_number"),
                rs.getObject("user_id", UUID.class), rs.getString("status"), rs.getString("return_method"),
                rs.getString("reason"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private ReturnDetail mapDetail(ResultSet rs) throws SQLException {
        return new ReturnDetail(rs.getObject("id", UUID.class), rs.getString("return_reference"),
                rs.getObject("order_id", UUID.class), rs.getString("order_number"),
                rs.getObject("user_id", UUID.class), rs.getString("status"), rs.getString("return_method"),
                rs.getString("pickup_address"), toInstant(rs.getTimestamp("pickup_scheduled_at")),
                rs.getString("reason"), rs.getObject("policy_id", UUID.class), rs.getObject("policy_version", Integer.class),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")),
                List.of(), List.of(), null);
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

    private record PolicyRow(UUID id, UUID categoryId, int version, LocalDate effectiveFrom, LocalDate effectiveTo,
                             int returnWindowDays, boolean fullRefundAllowed, boolean partialRefundAllowed,
                             BigDecimal restockingFeePercent, String policyText, boolean active, UUID createdBy,
                             Instant createdAt) {
    }

    private record ReturnItemPlan(UUID id, UUID orderItemId, UUID productId, UUID categoryId, int quantity,
                                  int orderQuantity, BigDecimal lineTotal, UUID policyId, int policyVersion,
                                  BigDecimal refundAmount) {
    }

    public record ReturnPolicyRequest(UUID categoryId, String effectiveFrom, String effectiveTo,
                                      Integer returnWindowDays, Boolean fullRefundAllowed,
                                      Boolean partialRefundAllowed, BigDecimal restockingFeePercent,
                                      String policyText) {
    }

    public record ReturnPolicyResponse(UUID id, UUID categoryId, int version, LocalDate effectiveFrom,
                                       LocalDate effectiveTo, int returnWindowDays, boolean fullRefundAllowed,
                                       boolean partialRefundAllowed, BigDecimal restockingFeePercent,
                                       String policyText, boolean active, UUID createdBy, Instant createdAt) {
    }

    public record ItemRequest(UUID orderItemId, UUID productId, UUID categoryId, Integer quantity) {
    }

    public record CreateReturnRequest(UUID orderId, String returnMethod, String pickupAddress, String reason,
                                      List<ItemRequest> items) {
    }

    public record SchedulePickupRequest(OffsetDateTime pickupScheduledAt, String pickupAddress) {
    }

    public record InspectionRequest(String outcome, String notes) {
    }

    public record DecisionRequest(String decision, String note) {
    }

    public record ReturnSummary(UUID id, String returnReference, UUID orderId, String orderNumber, UUID userId,
                                String status, String returnMethod, String reason, Instant createdAt,
                                Instant updatedAt) {
    }

    public record ReturnItemResponse(UUID id, UUID orderItemId, UUID productId, UUID categoryId, int quantity,
                                     int orderQuantity, BigDecimal lineTotal, UUID policyId, int policyVersion,
                                     String inspectionResult, String inspectionNote, BigDecimal refundAmount) {
    }

    public record InspectionResponse(UUID id, UUID inspectorId, String outcome, String notes, Instant inspectedAt) {
    }

    public record ReturnDetail(UUID id, String returnReference, UUID orderId, String orderNumber, UUID userId,
                               String status, String returnMethod, String pickupAddress,
                               Instant pickupScheduledAt, String reason, UUID policyId, Integer policyVersion,
                               Instant createdAt, Instant updatedAt, List<ReturnItemResponse> items,
                               List<InspectionResponse> inspections, Map<String, Object> refund) {
    }
}
