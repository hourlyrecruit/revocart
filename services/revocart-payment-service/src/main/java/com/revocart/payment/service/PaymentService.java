package com.revocart.payment.service;

import com.revocart.payment.client.OrderInternalClient;
import com.revocart.payment.client.RazorpayClient;
import com.revocart.payment.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
public class PaymentService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> ONLINE_METHODS = Set.of("UPI", "CARD", "NETBANKING", "WALLET");
    private static final Set<String> PURCHASE_METHODS = Set.of("UPI", "CARD", "NETBANKING", "WALLET", "COD");
    private static final Set<String> SELLING_METHODS = Set.of("BANK_TRANSFER", "UPI", "CASH", "CHEQUE");
    private static final Set<String> REFUND_STATUSES = Set.of("PROCESSING", "COMPLETED", "FAILED");

    private final JdbcTemplate jdbc;
    private final OrderInternalClient orderClient;
    private final RazorpayClient razorpayClient;
    private final ObjectMapper objectMapper;

    public PaymentService(JdbcTemplate jdbc, OrderInternalClient orderClient,
                          RazorpayClient razorpayClient, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.orderClient = orderClient;
        this.razorpayClient = razorpayClient;
        this.objectMapper = objectMapper;
    }

    public PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request) {
        return createPurchasePayment(userId, request, null);
    }

    public PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request, String idempotencyKey) {
        if (request.orderId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Order is required.");
        }
        String method = request.method() == null ? "" : request.method().trim().toUpperCase(Locale.ROOT);
        if (!PURCHASE_METHODS.contains(method)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD",
                    "Supported payment methods are UPI, CARD, NETBANKING, WALLET and COD.");
        }
        String key = normalizeIdempotencyKey(idempotencyKey);
        if (key != null) {
            List<PurchasePaymentResponse> existing = jdbc.query(
                    "SELECT * FROM purchase_payments WHERE user_id = ? AND idempotency_key = ?",
                    (rs, n) -> mapPurchase(rs), userId, key);
            if (!existing.isEmpty()) {
                PurchasePaymentResponse prior = existing.get(0);
                if (!prior.orderId().equals(request.orderId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used for another order.");
                }
                return prior;
            }
        }
        Map<String, Object> order = orderClient.getOrder(request.orderId());
        String orderUserId = String.valueOf(order.get("userId"));
        if (!orderUserId.equalsIgnoreCase(userId.toString())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        String orderStatus = String.valueOf(order.get("status"));
        if (!"PENDING_PAYMENT".equals(orderStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "Order is not awaiting payment.");
        }
        Long active = jdbc.queryForObject("""
                SELECT COUNT(*) FROM purchase_payments
                WHERE order_id = ? AND status IN ('SUCCESS', 'PAID_PENDING_CONFIRMATION', 'PENDING_COD', 'PROCESSING')
                """, Long.class, request.orderId());
        if (active != null && active > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID",
                    "An active or completed payment already exists for this order.");
        }
        BigDecimal amount = toDecimal(order.get("total")).setScale(2, RoundingMode.HALF_UP);
        String currency = order.get("currency") == null ? "INR" : String.valueOf(order.get("currency"));
        String orderNumber = String.valueOf(order.get("orderNumber"));

        UUID paymentId = UUID.randomUUID();
        String paymentReference = reference("RC-PAY");
        String initialStatus = "COD".equals(method) ? "PENDING_COD" : "PROCESSING";
        jdbc.update("""
                INSERT INTO purchase_payments (id, payment_reference, order_id, order_number, user_id, amount, currency,
                                               method, status, idempotency_key, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, paymentId, paymentReference, request.orderId(), orderNumber, userId, amount, currency,
                method, initialStatus, key);
        audit(paymentId, null, "PAYMENT_INITIATED", userId,
                "method=" + method + ", orderId=" + request.orderId() + ", amount=" + amount);

        if ("COD".equals(method)) {
            try {
                orderClient.confirmOrderPayment(request.orderId(), paymentId, paymentReference, userId);
            } catch (RuntimeException ex) {
                jdbc.update("""
                        UPDATE purchase_payments SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                        WHERE id = ?
                        """, "COD order confirmation failed.", paymentId);
                audit(paymentId, null, "PAYMENT_FAILED", userId, "COD order confirmation failed.");
                throw ex;
            }
            audit(paymentId, null, "COD_PAYMENT_CONFIRMED", userId, "Cash on delivery payment initiated.");
            return getPurchaseOwn(userId, paymentId);
        }

        try {
            Map<String, String> notes = new LinkedHashMap<>();
            notes.put("paymentId", paymentId.toString());
            notes.put("orderId", request.orderId().toString());
            notes.put("paymentReference", paymentReference);
            Map<String, Object> gatewayOrder = razorpayClient.createOrder(amount, currency, paymentReference, notes);
            String gatewayOrderId = String.valueOf(gatewayOrder.get("id"));
            jdbc.update("""
                    UPDATE purchase_payments
                    SET gateway_order_id = ?, gateway_reference = ?
                    WHERE id = ?
                    """, gatewayOrderId, gatewayOrderId, paymentId);
            audit(paymentId, null, "GATEWAY_ORDER_CREATED", userId, "gatewayOrderId=" + gatewayOrderId);
        } catch (RuntimeException ex) {
            jdbc.update("""
                    UPDATE purchase_payments SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                    WHERE id = ?
                    """, "Payment gateway order creation failed.", paymentId);
            audit(paymentId, null, "PAYMENT_FAILED", userId, "Gateway order creation failed.");
            throw ex;
        }
        return getPurchaseOwn(userId, paymentId);
    }

    public PurchasePaymentResponse verifyPurchasePayment(UUID userId, UUID paymentId, VerifyPaymentRequest request) {
        if (request == null || isBlank(request.razorpayPaymentId()) || isBlank(request.razorpaySignature())
                || isBlank(request.razorpayOrderId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Razorpay order id, payment id and signature are required.");
        }
        PurchasePaymentResponse payment = getPurchaseOwn(userId, paymentId);
        if ("COD".equals(payment.method())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_ONLINE_PAYMENT", "COD payments do not require verification.");
        }
        if (!request.razorpayOrderId().equals(payment.gatewayOrderId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_ORDER_MISMATCH",
                    "Payment does not belong to this gateway order.");
        }
        if (!razorpayClient.verifyCheckoutSignature(request.razorpayOrderId(), request.razorpayPaymentId(),
                request.razorpaySignature())) {
            audit(paymentId, null, "SIGNATURE_VERIFICATION_FAILED", userId, "Invalid Razorpay checkout signature.");
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_SIGNATURE_INVALID",
                    "Payment signature verification failed.");
        }
        if ("SUCCESS".equals(payment.status()) || "PARTIALLY_REFUNDED".equals(payment.status())
                || "REFUNDED".equals(payment.status())) {
            return payment;
        }
        if ("FAILED".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_FAILED", "Payment has already failed.");
        }
        if (!"PROCESSING".equals(payment.status()) && !"PAID_PENDING_CONFIRMATION".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_VERIFIABLE",
                    "Payment cannot be verified in status " + payment.status() + ".");
        }
        jdbc.update("""
                UPDATE purchase_payments
                SET gateway_payment_id = ?, gateway_signature = ?, gateway_reference = COALESCE(gateway_reference, ?),
                    status = 'PAID_PENDING_CONFIRMATION', paid_at = COALESCE(paid_at, NOW())
                WHERE id = ? AND status IN ('PROCESSING', 'PAID_PENDING_CONFIRMATION')
                """, request.razorpayPaymentId(), request.razorpaySignature(), request.razorpayPaymentId(), paymentId);
        audit(paymentId, null, "PAYMENT_SIGNATURE_VERIFIED", userId,
                "gatewayPaymentId=" + request.razorpayPaymentId());
        return confirmVerifiedPayment(paymentId, userId, "Buyer checkout verification");
    }

    public Map<String, Object> handleRazorpayWebhook(String rawBody, String signature) {
        if (!razorpayClient.verifyWebhookSignature(rawBody, signature)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WEBHOOK_SIGNATURE_INVALID",
                    "Webhook signature verification failed.");
        }
        Map<String, Object> envelope = parseMap(rawBody);
        String eventId = stringValue(envelope.get("id"));
        String eventType = stringValue(envelope.get("event"));
        if (eventId == null) {
            String headerEventId = UUID.randomUUID().toString();
            eventId = headerEventId;
        }
        if (eventType == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_EVENT_INVALID", "Webhook event type is missing.");
        }
        Long duplicate = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                Long.class, eventId);
        if (duplicate != null && duplicate > 0) {
            return Map.of("status", "DUPLICATE", "eventId", eventId);
        }
        UUID eventRowId = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO payment_webhook_events (id, provider, event_id, event_type, payload,
                                                        signature_verified, processing_status, received_at)
                    VALUES (?, 'RAZORPAY', ?, ?, ?, TRUE, 'PROCESSED', NOW())
                    """, eventRowId, eventId, eventType, rawBody);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return Map.of("status", "DUPLICATE", "eventId", eventId);
        }
        String outcome = "IGNORED";
        try {
            outcome = processWebhookEvent(eventType, envelope);
            jdbc.update("""
                    UPDATE payment_webhook_events SET processing_status = ?, processed_at = NOW()
                    WHERE id = ?
                    """, outcome, eventRowId);
        } catch (RuntimeException ex) {
            jdbc.update("""
                    UPDATE payment_webhook_events SET processing_status = 'FAILED', failure_reason = ?, processed_at = NOW()
                    WHERE id = ?
                    """, truncate(ex.getMessage(), 1000), eventRowId);
            throw ex;
        }
        return Map.of("status", "PROCESSED", "eventId", eventId, "outcome", outcome);
    }

    private String processWebhookEvent(String eventType, Map<String, Object> envelope) {
        Map<String, Object> payload = mapValue(envelope.get("payload"));
        if (eventType.startsWith("payment.")) {
            Map<String, Object> paymentEntity = mapValue(payload.get("payment"));
            Map<String, Object> entity = mapValue(paymentEntity.get("entity"));
            String gatewayOrderId = stringValue(entity.get("order_id"));
            String gatewayPaymentId = stringValue(entity.get("id"));
            Map<String, Object> notes = mapValue(entity.get("notes"));
            UUID paymentId = parseUuid(stringValue(notes.get("paymentId")));
            if (paymentId == null && gatewayOrderId != null) {
                List<UUID> ids = jdbc.query(
                        "SELECT id FROM purchase_payments WHERE gateway_order_id = ?",
                        (rs, n) -> rs.getObject("id", UUID.class), gatewayOrderId);
                paymentId = ids.isEmpty() ? null : ids.get(0);
            }
            if (paymentId == null) {
                return "IGNORED";
            }
            PurchasePaymentResponse payment = findPurchase(paymentId);
            if ("payment.captured".equals(eventType) || "order.paid".equals(eventType)) {
                if ("SUCCESS".equals(payment.status()) || "PARTIALLY_REFUNDED".equals(payment.status())
                        || "REFUNDED".equals(payment.status())) {
                    return "ALREADY_PROCESSED";
                }
                jdbc.update("""
                        UPDATE purchase_payments
                        SET gateway_payment_id = COALESCE(gateway_payment_id, ?),
                            gateway_reference = COALESCE(gateway_reference, ?),
                            status = 'PAID_PENDING_CONFIRMATION', paid_at = COALESCE(paid_at, NOW())
                        WHERE id = ? AND status IN ('PROCESSING', 'PAID_PENDING_CONFIRMATION', 'FAILED')
                        """, gatewayPaymentId, gatewayPaymentId, paymentId);
                audit(paymentId, null, "WEBHOOK_PAYMENT_CAPTURED", null, "eventType=" + eventType);
                confirmVerifiedPayment(paymentId, payment.userId(), "Razorpay webhook " + eventType);
                return "PAYMENT_CONFIRMED";
            }
            if ("payment.failed".equals(eventType)) {
                if (Set.of("SUCCESS", "PAID_PENDING_CONFIRMATION", "PARTIALLY_REFUNDED", "REFUNDED")
                        .contains(payment.status())) {
                    return "ALREADY_PROCESSED";
                }
                String reason = stringValue(entity.get("error_description"));
                jdbc.update("""
                        UPDATE purchase_payments SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                        WHERE id = ? AND status IN ('PROCESSING', 'FAILED')
                        """, reason == null ? "Payment failed at gateway." : reason, paymentId);
                audit(paymentId, null, "WEBHOOK_PAYMENT_FAILED", null, "eventType=" + eventType);
                return "PAYMENT_FAILED";
            }
            return "IGNORED";
        }
        if (eventType.startsWith("refund.")) {
            Map<String, Object> refundEntity = mapValue(mapValue(payload.get("refund")).get("entity"));
            String gatewayRefundId = stringValue(refundEntity.get("id"));
            String gatewayPaymentId = stringValue(refundEntity.get("payment_id"));
            if (gatewayRefundId == null) {
                return "IGNORED";
            }
            List<RefundRow> refunds = jdbc.query(
                    "SELECT * FROM payment_refunds WHERE gateway_refund_id = ?",
                    (rs, n) -> mapRefundRow(rs), gatewayRefundId);
            if (refunds.isEmpty() && gatewayPaymentId != null) {
                refunds = jdbc.query("""
                        SELECT r.* FROM payment_refunds r
                        JOIN purchase_payments p ON p.id = r.payment_id
                        WHERE p.gateway_payment_id = ? AND r.gateway_refund_id IS NULL
                        ORDER BY r.created_at DESC
                        """, (rs, n) -> mapRefundRow(rs), gatewayPaymentId);
            }
            if (refunds.isEmpty()) {
                return "IGNORED";
            }
            RefundRow refund = refunds.get(0);
            if ("refund.processed".equals(eventType) || "refund.created".equals(eventType)) {
                String gatewayStatus = stringValue(refundEntity.get("status"));
                if ("failed".equalsIgnoreCase(gatewayStatus)) {
                    markRefundStatus(refund.id(), "FAILED", gatewayRefundId, "Gateway reported refund failure.");
                } else {
                    markRefundStatus(refund.id(), "COMPLETED", gatewayRefundId, null);
                }
                return "REFUND_UPDATED";
            }
            if ("refund.failed".equals(eventType)) {
                markRefundStatus(refund.id(), "FAILED", gatewayRefundId, "Gateway reported refund failure.");
                return "REFUND_FAILED";
            }
        }
        return "IGNORED";
    }

    private PurchasePaymentResponse confirmVerifiedPayment(UUID paymentId, UUID userId, String note) {
        PurchasePaymentResponse payment = findPurchase(paymentId);
        if (Set.of("SUCCESS", "PARTIALLY_REFUNDED", "REFUNDED").contains(payment.status())) {
            return payment;
        }
        if (!"PAID_PENDING_CONFIRMATION".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_VERIFIABLE",
                    "Payment is not ready for order confirmation.");
        }
        try {
            orderClient.confirmOrderPayment(payment.orderId(), payment.id(), payment.paymentReference(), userId);
        } catch (RuntimeException ex) {
            audit(payment.id(), null, "ORDER_CONFIRMATION_PENDING", userId, note + ": " + ex.getMessage());
            throw ex;
        }
        jdbc.update("""
                UPDATE purchase_payments
                SET status = 'SUCCESS', completed_at = COALESCE(completed_at, NOW()), failure_reason = NULL
                WHERE id = ? AND status = 'PAID_PENDING_CONFIRMATION'
                """, payment.id());
        audit(payment.id(), null, "PAYMENT_SUCCESS", userId, note);
        return findPurchase(payment.id());
    }

    public RefundResponse createRefund(UUID actorId, UUID paymentId, CreateRefundRequest request) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund amount must be greater than zero.");
        }
        PurchasePaymentResponse payment = findPurchase(paymentId);
        String key = normalizeIdempotencyKey(request.idempotencyKey());
        if (key != null) {
            List<RefundResponse> existing = jdbc.query(
                    "SELECT * FROM payment_refunds WHERE payment_id = ? AND idempotency_key = ?",
                    (rs, n) -> mapRefund(rs), paymentId, key);
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }
        if (!"SUCCESS".equals(payment.status()) && !"PARTIALLY_REFUNDED".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_REFUNDABLE",
                    "Only successful payments can be refunded.");
        }
        BigDecimal alreadyRefunded = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM payment_refunds
                WHERE payment_id = ? AND status IN ('PROCESSING', 'COMPLETED')
                """, BigDecimal.class, paymentId);
        BigDecimal refundable = payment.amount().subtract(alreadyRefunded == null ? BigDecimal.ZERO : alreadyRefunded);
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(refundable) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXCEEDS_BALANCE",
                    "Refund amount exceeds the remaining refundable amount of " + refundable + ".");
        }
        UUID refundId = UUID.randomUUID();
        String refundReference = reference("RC-REF");
        String reason = isBlank(request.reason()) ? "Refund requested." : request.reason().trim();
        if ("COD".equals(payment.method())) {
            jdbc.update("""
                    INSERT INTO payment_refunds (id, refund_reference, payment_id, order_id, user_id, amount, currency,
                                                reason, status, idempotency_key, created_by, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?, ?, NOW())
                    """, refundId, refundReference, payment.id(), payment.orderId(), payment.userId(), amount,
                    payment.currency(), reason, key, actorId);
            audit(payment.id(), refundId, "COD_REFUND_RECORDED", actorId, "amount=" + amount + ", reason=" + reason);
            return getRefundById(refundId);
        }
        if (isBlank(payment.gatewayPaymentId())) {
            throw new ApiException(HttpStatus.CONFLICT, "GATEWAY_PAYMENT_MISSING",
                    "Payment has no gateway payment reference; cannot process online refund.");
        }
        jdbc.update("""
                INSERT INTO payment_refunds (id, refund_reference, payment_id, order_id, user_id, amount, currency,
                                            reason, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?, ?, NOW())
                """, refundId, refundReference, payment.id(), payment.orderId(), payment.userId(), amount,
                payment.currency(), reason, key, actorId);
        try {
            Map<String, Object> gatewayRefund = razorpayClient.createRefund(
                    payment.gatewayPaymentId(), amount, reason, refundReference);
            String gatewayRefundId = String.valueOf(gatewayRefund.get("id"));
            String gatewayStatus = stringValue(gatewayRefund.get("status"));
            if ("failed".equalsIgnoreCase(gatewayStatus)) {
                jdbc.update("""
                        UPDATE payment_refunds SET status = 'FAILED', gateway_refund_id = ?,
                                                     failure_reason = 'Gateway rejected refund.', completed_at = NOW()
                        WHERE id = ?
                        """, gatewayRefundId, refundId);
                audit(payment.id(), refundId, "REFUND_FAILED", actorId, "gatewayRefundId=" + gatewayRefundId);
            } else {
                jdbc.update("""
                        UPDATE payment_refunds SET gateway_refund_id = ? WHERE id = ?
                        """, gatewayRefundId, refundId);
                audit(payment.id(), refundId, "REFUND_INITIATED", actorId,
                        "amount=" + amount + ", gatewayRefundId=" + gatewayRefundId);
            }
        } catch (RuntimeException ex) {
            jdbc.update("""
                    UPDATE payment_refunds SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                    WHERE id = ?
                    """, truncate(ex.getMessage(), 1000), refundId);
            audit(payment.id(), refundId, "REFUND_FAILED", actorId, "Gateway refund request failed.");
            throw ex;
        }
        return getRefundById(refundId);
    }

    public RefundResponse updateRefundStatus(UUID actorId, UUID refundId, UpdateRefundStatusRequest request) {
        if (request == null || request.status() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund status is required.");
        }
        String target = request.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PROCESSING", "COMPLETED", "FAILED").contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REFUND_STATUS",
                    "Refund status must be PROCESSING, COMPLETED or FAILED.");
        }
        RefundRow row = mapRefundRow(jdbc.queryForObject(
                "SELECT * FROM payment_refunds WHERE id = ?", (rs, n) -> rs, refundId));
        if ("COMPLETED".equals(row.status()) || "FAILED".equals(row.status())) {
            return mapRefund(jdbc.queryForObject("SELECT * FROM payment_refunds WHERE id = ?",
                    (rs, n) -> rs, refundId));
        }
        markRefundStatus(refundId, target, row.gatewayRefundId(), request.failureReason());
        audit(row.paymentId(), refundId, "REFUND_" + target, actorId,
                isBlank(request.note()) ? "Refund status updated to " + target : request.note().trim());
        return getRefundById(refundId);
    }

    private void markRefundStatus(UUID refundId, String status, String gatewayRefundId, String failureReason) {
        RefundRow row = mapRefundRow(jdbc.queryForObject(
                "SELECT * FROM payment_refunds WHERE id = ?", (rs, n) -> rs, refundId));
        int changed = jdbc.update("""
                UPDATE payment_refunds
                SET status = ?, gateway_refund_id = COALESCE(gateway_refund_id, ?), failure_reason = ?,
                    completed_at = CASE WHEN ? IN ('COMPLETED', 'FAILED') THEN COALESCE(completed_at, NOW()) ELSE completed_at END
                WHERE id = ? AND status = 'PROCESSING'
                """, status, gatewayRefundId, failureReason, status, refundId);
        if (changed > 0 && "COMPLETED".equals(status)) {
            BigDecimal completed = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(amount), 0) FROM payment_refunds WHERE payment_id = ? AND status = 'COMPLETED'
                    """, BigDecimal.class, row.paymentId());
            PurchasePaymentResponse payment = findPurchase(row.paymentId());
            String paymentStatus = completed != null && completed.compareTo(payment.amount()) >= 0
                    ? "REFUNDED" : "PARTIALLY_REFUNDED";
            jdbc.update("UPDATE purchase_payments SET status = ? WHERE id = ? AND status = 'SUCCESS'",
                    paymentStatus, row.paymentId());
            if (changed > 0) {
                // If the payment was already partially refunded, update it too.
                jdbc.update("UPDATE purchase_payments SET status = ? WHERE id = ? AND status = 'PARTIALLY_REFUNDED'",
                        paymentStatus, row.paymentId());
            }
            audit(row.paymentId(), refundId, "REFUND_COMPLETED", null, "amount=" + row.amount());
        } else if (changed > 0 && "FAILED".equals(status)) {
            audit(row.paymentId(), refundId, "REFUND_FAILED", null,
                    failureReason == null ? "Refund failed." : failureReason);
        }
    }

    public RefundResponse createRefundInternal(InternalRefundRequest request) {
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund payment and amount are required.");
        }
        UUID paymentId = request.paymentId();
        if (paymentId == null && request.orderId() != null) {
            List<UUID> ids = jdbc.query("""
                    SELECT id FROM purchase_payments
                    WHERE order_id = ? AND status IN ('SUCCESS', 'PARTIALLY_REFUNDED')
                    ORDER BY created_at DESC
                    """, (rs, n) -> rs.getObject("id", UUID.class), request.orderId());
            paymentId = ids.isEmpty() ? null : ids.get(0);
        }
        if (paymentId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                    "No refundable payment was found for the order.");
        }
        return createRefund(request.actorId(), paymentId,
                new CreateRefundRequest(request.amount(), request.reason(), request.idempotencyKey()));
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> listRefundsOwn(UUID userId, UUID paymentId) {
        getPurchaseOwn(userId, paymentId);
        return jdbc.query("SELECT * FROM payment_refunds WHERE payment_id = ? ORDER BY created_at DESC",
                (rs, n) -> mapRefund(rs), paymentId);
    }

    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> listAdminRefunds(String status, UUID paymentId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!isBlank(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (paymentId != null) {
            where.append(" AND payment_id = ?");
            params.add(paymentId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM payment_refunds" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<RefundResponse> content = jdbc.query(
                "SELECT * FROM payment_refunds" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapRefund(rs), pageParams.toArray());
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public List<PaymentAuditResponse> listAudit(UUID paymentId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        if (paymentId != null) {
            return jdbc.query("""
                    SELECT * FROM payment_audit_logs WHERE payment_id = ?
                    ORDER BY created_at DESC LIMIT ? OFFSET ?
                    """, (rs, n) -> mapAudit(rs), paymentId, safeSize, safePage * safeSize);
        }
        return jdbc.query("""
                SELECT * FROM payment_audit_logs ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, (rs, n) -> mapAudit(rs), safeSize, safePage * safeSize);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> reconciliation(String from, String to) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        StringBuilder dateClause = new StringBuilder();
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            dateClause.append(" AND created_at >= ?");
            params.add(Timestamp.from(fromDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant()));
        }
        if (toDate != null) {
            dateClause.append(" AND created_at < ?");
            params.add(Timestamp.from(toDate.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant()));
        }
        List<Map<String, Object>> byMethod = jdbc.query("""
                SELECT method, status, COUNT(*) AS payment_count, COALESCE(SUM(amount), 0) AS amount
                FROM purchase_payments WHERE 1 = 1
                """ + dateClause + " GROUP BY method, status ORDER BY method, status",
                (rs, n) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("method", rs.getString("method"));
                    row.put("status", rs.getString("status"));
                    row.put("paymentCount", rs.getLong("payment_count"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    return row;
                }, params.toArray());
        BigDecimal collected = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM purchase_payments
                WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')
                """ + dateClause, BigDecimal.class, params.toArray());
        BigDecimal refunds = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM payment_refunds
                WHERE status IN ('PROCESSING', 'COMPLETED')
                """ + dateClause, BigDecimal.class, params.toArray());
        Long mismatches = jdbc.queryForObject("""
                SELECT COUNT(*) FROM purchase_payments
                WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED') AND method <> 'COD'
                  AND gateway_payment_id IS NULL
                """ + dateClause, Long.class, params.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", fromDate == null ? null : fromDate.toString());
        result.put("to", toDate == null ? null : toDate.toString());
        result.put("byMethodAndStatus", byMethod);
        result.put("collectedAmount", collected == null ? BigDecimal.ZERO : collected);
        result.put("refundAmount", refunds == null ? BigDecimal.ZERO : refunds);
        result.put("netCollectedAmount", (collected == null ? BigDecimal.ZERO : collected)
                .subtract(refunds == null ? BigDecimal.ZERO : refunds));
        result.put("gatewayReferenceMismatchCount", mismatches == null ? 0 : mismatches);
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchasePaymentResponse> listPurchaseOwn(UUID userId, String status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE user_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_payments" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<PurchasePaymentResponse> content = jdbc.query(
                "SELECT * FROM purchase_payments" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapPurchase(rs), pageParams.toArray());
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public PurchasePaymentResponse getPurchaseOwn(UUID userId, UUID id) {
        List<PurchasePaymentResponse> rows = jdbc.query(
                "SELECT * FROM purchase_payments WHERE id = ? AND user_id = ?",
                (rs, rowNum) -> mapPurchase(rs), id, userId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<SellingPaymentResponse> listSellingOwn(UUID customerId, UUID requestId, String status,
                                                               int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE customer_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(customerId);
        if (requestId != null) {
            where.append(" AND selling_request_id = ?");
            params.add(requestId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM selling_payments" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<SellingPaymentResponse> content = jdbc.query(
                "SELECT * FROM selling_payments" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapSelling(rs), pageParams.toArray());
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional
    public SellingPaymentResponse recordSellingPaymentInternal(SellingPaymentRecordRequest request) {
        if (request.sellingRequestId() == null || request.customerId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Selling request and customer are required.");
        }
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Amount must be greater than zero.");
        }
        String outcome = request.outcome() == null ? "" : request.outcome().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("COMPLETED", "FAILED").contains(outcome)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_OUTCOME", "Outcome must be COMPLETED or FAILED.");
        }
        String method = request.method() == null || request.method().isBlank()
                ? "BANK_TRANSFER" : request.method().trim().toUpperCase(Locale.ROOT);
        if (!SELLING_METHODS.contains(method)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD",
                    "Supported payout methods are BANK_TRANSFER, UPI, CASH and CHEQUE.");
        }
        UUID id = UUID.randomUUID();
        String paymentReference = reference("RC-SPAY");
        String providerReference = request.reference() == null || request.reference().isBlank()
                ? null
                : request.reference().trim();
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        String currency = request.currency() == null || request.currency().isBlank() ? "INR" : request.currency();
        jdbc.update("""
                INSERT INTO selling_payments (id, payment_reference, selling_request_id, selling_request_reference,
                                              customer_id, amount, currency, method, status, provider_reference,
                                              failure_reason, recorded_by, created_at, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), ?)
                """,
                id, paymentReference, request.sellingRequestId(), request.sellingRequestReference(),
                request.customerId(), amount, currency, method, outcome, providerReference,
                outcome.equals("FAILED") ? (request.failureReason() == null ? "Payment failed." : request.failureReason()) : null,
                request.recordedBy(),
                outcome.equals("COMPLETED") ? Timestamp.from(Instant.now()) : null);
        return getSellingById(id);
    }

    @Transactional(readOnly = true)
    public List<SellingPaymentResponse> listSellingForRequestInternal(UUID requestId) {
        return jdbc.query(
                "SELECT * FROM selling_payments WHERE selling_request_id = ? ORDER BY created_at DESC",
                (rs, rowNum) -> mapSelling(rs), requestId);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminPaymentRow> listAdminPayments(String type, String status, String query, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        String normalizedType = type == null || type.isBlank() ? "ALL" : type.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ALL", "PURCHASE", "SELLING").contains(normalizedType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_TYPE", "Type must be PURCHASE or SELLING.");
        }
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM (
                    SELECT id, 'PURCHASE' AS payment_type, payment_reference, user_id,
                           order_id AS related_id, order_number AS related_reference,
                           amount, currency, method, status, gateway_reference AS provider_reference,
                           failure_reason, created_at, completed_at
                    FROM purchase_payments
                    UNION ALL
                    SELECT id, 'SELLING' AS payment_type, payment_reference, customer_id AS user_id,
                           selling_request_id AS related_id, selling_request_reference AS related_reference,
                           amount, currency, method, status, provider_reference,
                           failure_reason, created_at, completed_at
                    FROM selling_payments
                ) p WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();
        if (!"ALL".equals(normalizedType)) {
            sql.append(" AND p.payment_type = ?");
            params.add(normalizedType);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND p.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            sql.append(" AND (LOWER(p.payment_reference) LIKE ? OR LOWER(COALESCE(p.related_reference, '')) LIKE ? " +
                    "OR LOWER(COALESCE(p.provider_reference, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + sql + ") c", Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<AdminPaymentRow> content = jdbc.query(
                sql + " ORDER BY p.created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new AdminPaymentRow(
                        rs.getObject("id", UUID.class), rs.getString("payment_type"),
                        rs.getString("payment_reference"), rs.getObject("user_id", UUID.class),
                        rs.getObject("related_id", UUID.class), rs.getString("related_reference"),
                        rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("method"),
                        rs.getString("status"), rs.getString("provider_reference"), rs.getString("failure_reason"),
                        toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("completed_at"))),
                pageParams.toArray());
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        BigDecimal purchaseRevenue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM purchase_payments WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')",
                BigDecimal.class);
        BigDecimal refunded = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM payment_refunds WHERE status = 'COMPLETED'", BigDecimal.class);
        Long purchaseCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')",
                Long.class);
        Long purchaseFailed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE status = 'FAILED'", Long.class);
        Long codPending = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE status = 'PENDING_COD'", Long.class);
        BigDecimal sellingPaid = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM selling_payments WHERE status = 'COMPLETED'", BigDecimal.class);
        Long sellingCompletedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM selling_payments WHERE status = 'COMPLETED'", Long.class);
        Long sellingFailedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM selling_payments WHERE status = 'FAILED'", Long.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("purchaseRevenue", purchaseRevenue == null ? BigDecimal.ZERO : purchaseRevenue);
        result.put("refundedAmount", refunded == null ? BigDecimal.ZERO : refunded);
        result.put("netPurchaseRevenue", (purchaseRevenue == null ? BigDecimal.ZERO : purchaseRevenue)
                .subtract(refunded == null ? BigDecimal.ZERO : refunded));
        result.put("purchaseCount", purchaseCount == null ? 0 : purchaseCount);
        result.put("purchaseFailedCount", purchaseFailed == null ? 0 : purchaseFailed);
        result.put("codPendingCount", codPending == null ? 0 : codPending);
        result.put("sellingPaidAmount", sellingPaid == null ? BigDecimal.ZERO : sellingPaid);
        result.put("sellingCompletedCount", sellingCompletedCount == null ? 0 : sellingCompletedCount);
        result.put("sellingFailedCount", sellingFailedCount == null ? 0 : sellingFailedCount);
        return result;
    }

    private PurchasePaymentResponse findPurchase(UUID id) {
        List<PurchasePaymentResponse> rows = jdbc.query(
                "SELECT * FROM purchase_payments WHERE id = ?", (rs, n) -> mapPurchase(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return rows.get(0);
    }

    private RefundResponse getRefundById(UUID id) {
        List<RefundResponse> rows = jdbc.query(
                "SELECT * FROM payment_refunds WHERE id = ?", (rs, n) -> mapRefund(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "Refund was not found.");
        }
        return rows.get(0);
    }

    private SellingPaymentResponse getSellingById(UUID id) {
        List<SellingPaymentResponse> rows = jdbc.query(
                "SELECT * FROM selling_payments WHERE id = ?", (rs, rowNum) -> mapSelling(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return rows.get(0);
    }

    private PurchasePaymentResponse mapPurchase(ResultSet rs) throws SQLException {
        String gatewayOrderId = rs.getString("gateway_order_id");
        String gatewayPaymentId = rs.getString("gateway_payment_id");
        return new PurchasePaymentResponse(
                rs.getObject("id", UUID.class), rs.getString("payment_reference"),
                rs.getObject("order_id", UUID.class), rs.getString("order_number"),
                rs.getObject("user_id", UUID.class), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("method"), rs.getString("status"), rs.getString("gateway_reference"),
                rs.getString("failure_reason"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("completed_at")),
                gatewayOrderId, gatewayPaymentId, "COD".equals(rs.getString("method")) ? null : razorpayClient.keyId());
    }

    private RefundRow mapRefundRow(ResultSet rs) throws SQLException {
        return new RefundRow(
                rs.getObject("id", UUID.class), rs.getString("refund_reference"),
                rs.getObject("payment_id", UUID.class), rs.getObject("order_id", UUID.class),
                rs.getObject("user_id", UUID.class), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("reason"), rs.getString("status"), rs.getString("gateway_refund_id"),
                rs.getString("failure_reason"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("completed_at")));
    }

    private RefundResponse mapRefund(ResultSet rs) throws SQLException {
        RefundRow row = mapRefundRow(rs);
        return new RefundResponse(row.id(), row.refundReference(), row.paymentId(), row.orderId(), row.userId(),
                row.amount(), row.currency(), row.reason(), row.status(), row.gatewayRefundId(),
                row.failureReason(), row.createdAt(), row.completedAt());
    }

    private SellingPaymentResponse mapSelling(ResultSet rs) throws SQLException {
        return new SellingPaymentResponse(
                rs.getObject("id", UUID.class), rs.getString("payment_reference"),
                rs.getObject("selling_request_id", UUID.class), rs.getString("selling_request_reference"),
                rs.getObject("customer_id", UUID.class), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("method"), rs.getString("status"), rs.getString("provider_reference"),
                rs.getString("failure_reason"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("completed_at")));
    }

    private PaymentAuditResponse mapAudit(ResultSet rs) throws SQLException {
        return new PaymentAuditResponse(
                rs.getObject("id", UUID.class), rs.getObject("payment_id", UUID.class),
                rs.getObject("refund_id", UUID.class), rs.getString("action"),
                rs.getObject("actor_id", UUID.class), rs.getString("details"),
                toInstant(rs.getTimestamp("created_at")));
    }

    private void audit(UUID paymentId, UUID refundId, String action, UUID actorId, String details) {
        jdbc.update("""
                INSERT INTO payment_audit_logs (id, payment_id, refund_id, action, actor_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), paymentId, refundId, action, actorId, truncate(details, 2000));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseMap(String raw) {
        try {
            Object parsed = objectMapper.readValue(raw, Map.class);
            if (parsed instanceof Map<?, ?> map) {
                return (Map<String, Object>) map;
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_PAYLOAD_INVALID", "Webhook payload is invalid.");
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_PAYLOAD_INVALID", "Webhook payload is invalid.");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mapValue(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private UUID parseUuid(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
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

    private String normalizeIdempotencyKey(String key) {
        if (isBlank(key)) {
            return null;
        }
        String normalized = key.trim();
        if (normalized.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Idempotency-Key must be 120 characters or fewer.");
        }
        return normalized;
    }

    private <T> PageResponse<T> page(List<T> content, int page, int size, long totalElements) {
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageResponse<>(content, page, size, totalElements, totalPages,
                page == 0, totalPages == 0 || page >= totalPages - 1);
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(value));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record RefundRow(UUID id, String refundReference, UUID paymentId, UUID orderId, UUID userId,
                             BigDecimal amount, String currency, String reason, String status,
                             String gatewayRefundId, String failureReason, Instant createdAt, Instant completedAt) {
    }

    public record CreatePaymentRequest(UUID orderId, String method) {
    }

    public record VerifyPaymentRequest(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature) {
    }

    public record CreateRefundRequest(BigDecimal amount, String reason, String idempotencyKey) {
    }

    public record UpdateRefundStatusRequest(String status, String failureReason, String note) {
    }

    public record InternalRefundRequest(UUID paymentId, UUID orderId, BigDecimal amount, String reason,
                                        String idempotencyKey, UUID actorId) {
    }

    public record SellingPaymentRecordRequest(UUID sellingRequestId, String sellingRequestReference,
                                              UUID customerId, BigDecimal amount, String currency,
                                              String method, String reference, String outcome,
                                              String failureReason, UUID recordedBy) {
    }

    public record PurchasePaymentResponse(UUID id, String paymentReference, UUID orderId, String orderNumber,
                                          UUID userId, BigDecimal amount, String currency, String method,
                                          String status, String gatewayReference, String failureReason,
                                          Instant createdAt, Instant completedAt,
                                          String gatewayOrderId, String gatewayPaymentId, String razorpayKeyId) {
        public PurchasePaymentResponse(UUID id, String paymentReference, UUID orderId, String orderNumber,
                                       UUID userId, BigDecimal amount, String currency, String method,
                                       String status, String gatewayReference, String failureReason,
                                       Instant createdAt, Instant completedAt) {
            this(id, paymentReference, orderId, orderNumber, userId, amount, currency, method, status,
                    gatewayReference, failureReason, createdAt, completedAt, null, null, null);
        }
    }

    public record RefundResponse(UUID id, String refundReference, UUID paymentId, UUID orderId, UUID userId,
                                 BigDecimal amount, String currency, String reason, String status,
                                 String gatewayRefundId, String failureReason, Instant createdAt,
                                 Instant completedAt) {
    }

    public record PaymentAuditResponse(UUID id, UUID paymentId, UUID refundId, String action, UUID actorId,
                                       String details, Instant createdAt) {
    }

    public record SellingPaymentResponse(UUID id, String paymentReference, UUID sellingRequestId,
                                         String sellingRequestReference, UUID customerId, BigDecimal amount,
                                         String currency, String method, String status, String providerReference,
                                         String failureReason, Instant createdAt, Instant completedAt) {
    }

    public record AdminPaymentRow(UUID id, String type, String paymentReference, UUID userId, UUID relatedId,
                                  String relatedReference, BigDecimal amount, String currency, String method,
                                  String status, String providerReference, String failureReason,
                                  Instant createdAt, Instant completedAt) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
