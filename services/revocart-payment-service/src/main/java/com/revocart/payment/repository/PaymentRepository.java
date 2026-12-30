package com.revocart.payment.repository;

import com.revocart.payment.dto.request.CreatePaymentRequest;
import com.revocart.payment.dto.request.CreateRefundRequest;
import com.revocart.payment.dto.request.InternalRefundRequest;
import com.revocart.payment.dto.request.SellingPaymentRecordRequest;
import com.revocart.payment.dto.request.UpdateRefundStatusRequest;
import com.revocart.payment.dto.request.VerifyPaymentRequest;
import com.revocart.payment.dto.response.AdminPaymentRow;
import com.revocart.payment.dto.response.PaymentAuditResponse;
import com.revocart.payment.dto.response.PageResponse;
import com.revocart.payment.dto.response.PurchasePaymentResponse;
import com.revocart.payment.dto.response.RefundResponse;
import com.revocart.payment.dto.response.SellingPaymentResponse;

import com.revocart.payment.client.OrderInternalClient;
import com.revocart.payment.config.CorrelationIdFilter;
import com.revocart.payment.client.RazorpayClient;
import com.revocart.payment.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.MDC;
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

@Repository
public class PaymentRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> ONLINE_METHODS = Set.of("UPI", "CARD", "NETBANKING", "WALLET");
    private static final Set<String> PURCHASE_METHODS = Set.of("UPI", "CARD", "NETBANKING", "WALLET", "COD");
    private static final Set<String> SELLING_METHODS = Set.of("BANK_TRANSFER", "UPI", "CASH", "CHEQUE");
    private static final Set<String> REFUND_STATUSES = Set.of("PROCESSING", "COMPLETED", "FAILED");

    private final EntityManager em;
    private final OrderInternalClient orderClient;
    private final RazorpayClient razorpayClient;
    private final ObjectMapper objectMapper;
    private final String paymentFailureAction;

    public PaymentRepository(EntityManager em, OrderInternalClient orderClient,
                          RazorpayClient razorpayClient, ObjectMapper objectMapper,
                          @org.springframework.beans.factory.annotation.Value(
                                  "${revocart.order.payment-failure-action:KEEP_PENDING}") String paymentFailureAction) {
        this.em = em;
        this.orderClient = orderClient;
        this.razorpayClient = razorpayClient;
        this.objectMapper = objectMapper;
        this.paymentFailureAction = paymentFailureAction == null ? "KEEP_PENDING"
                : paymentFailureAction.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request) {
        return createPurchasePayment(userId, request, null);
    }

    @Transactional(noRollbackFor = ApiException.class)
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
            List<Tuple> existingTuples = queryTuples(
                    "SELECT * FROM purchase_payments WHERE user_id = ? AND idempotency_key = ? " +
                            "ORDER BY created_at DESC, id DESC LIMIT 1", userId, key);
            List<PurchasePaymentResponse> existing = new ArrayList<>();
            for (Tuple t : existingTuples) {
                existing.add(mapPurchase(t));
            }
            if (!existing.isEmpty()) {
                PurchasePaymentResponse prior = existing.get(0);
                if (!prior.orderId().equals(request.orderId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used for another order.");
                }
                if (!"FAILED".equals(prior.status())) {
                    return prior;
                }
                // A failed attempt may be retried with the same key; a new payment row is created.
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
        Long active = singleLong("""
                SELECT COUNT(*) FROM purchase_payments
                WHERE order_id = ? AND status IN ('SUCCESS', 'PAID_PENDING_CONFIRMATION', 'PENDING_COD', 'PROCESSING')
                """, request.orderId());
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
        em.createNativeQuery("""
                INSERT INTO purchase_payments (id, payment_reference, order_id, order_number, user_id, amount, currency,
                                               method, status, idempotency_key, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, paymentId)
                .setParameter(2, paymentReference)
                .setParameter(3, request.orderId())
                .setParameter(4, orderNumber)
                .setParameter(5, userId)
                .setParameter(6, amount)
                .setParameter(7, currency)
                .setParameter(8, method)
                .setParameter(9, initialStatus)
                .setParameter(10, key)
                .executeUpdate();
        audit(paymentId, null, "PAYMENT_INITIATED", userId,
                "method=" + method + ", orderId=" + request.orderId() + ", amount=" + amount);
        startPaymentSaga(paymentId, request.orderId(), "STARTED", "PAYMENT_INITIATED", null, null);
        enqueuePaymentOutbox("revocart.payments.v1", "PaymentInitiated", paymentId.toString(),
                Map.of("paymentId", paymentId.toString(), "orderId", request.orderId().toString(), "status", initialStatus));

        if ("COD".equals(method)) {
            try {
                orderClient.confirmOrderPayment(request.orderId(), paymentId, paymentReference, userId);
            } catch (RuntimeException ex) {
                em.createNativeQuery("""
                        UPDATE purchase_payments SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                        WHERE id = ?
                        """)
                        .setParameter(1, "COD order confirmation failed.")
                        .setParameter(2, paymentId)
                        .executeUpdate();
                audit(paymentId, null, "PAYMENT_FAILED", userId, "COD order confirmation failed.");
                updatePaymentSaga(paymentId, request.orderId(), "FAILED", "COD_CONFIRMATION", "COD order confirmation failed.",
                        "CANCEL".equals(paymentFailureAction) ? "ORDER_CANCEL_ATTEMPTED" : "NONE");
                enqueuePaymentOutbox("revocart.payments.v1", "PaymentFailed", paymentId.toString(),
                        Map.of("paymentId", paymentId.toString(), "orderId", request.orderId().toString(), "reason", "COD order confirmation failed."));
                if ("CANCEL".equals(paymentFailureAction)) {
                    try { orderClient.cancelOrder(request.orderId(), "COD order confirmation failed."); }
                    catch (RuntimeException ignored) { }
                }
                throw ex;
            }
            audit(paymentId, null, "COD_PAYMENT_CONFIRMED", userId, "Cash on delivery payment initiated.");
            updatePaymentSaga(paymentId, request.orderId(), "COMPLETED", "COD_CONFIRMED", null, "NONE");
            enqueuePaymentOutbox("revocart.payments.v1", "PaymentConfirmed", paymentId.toString(),
                    Map.of("paymentId", paymentId.toString(), "orderId", request.orderId().toString(), "status", "PENDING_COD"));
            return getPurchaseOwn(userId, paymentId);
        }

        try {
            Map<String, String> notes = new LinkedHashMap<>();
            notes.put("paymentId", paymentId.toString());
            notes.put("orderId", request.orderId().toString());
            notes.put("paymentReference", paymentReference);
            Map<String, Object> gatewayOrder = razorpayClient.createOrder(amount, currency, paymentReference, notes);
            String gatewayOrderId = String.valueOf(gatewayOrder.get("id"));
            em.createNativeQuery("""
                    UPDATE purchase_payments
                    SET gateway_order_id = ?, gateway_reference = ?
                    WHERE id = ?
                    """)
                    .setParameter(1, gatewayOrderId)
                    .setParameter(2, gatewayOrderId)
                    .setParameter(3, paymentId)
                    .executeUpdate();
            audit(paymentId, null, "GATEWAY_ORDER_CREATED", userId, "gatewayOrderId=" + gatewayOrderId);
            updatePaymentSaga(paymentId, request.orderId(), "PROCESSING", "GATEWAY_ORDER_CREATED", null, "NONE");
            enqueuePaymentOutbox("revocart.payments.v1", "GatewayOrderCreated", paymentId.toString(),
                    Map.of("paymentId", paymentId.toString(), "orderId", request.orderId().toString(), "gatewayOrderId", gatewayOrderId));
        } catch (RuntimeException ex) {
            em.createNativeQuery("""
                    UPDATE purchase_payments SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, "Payment gateway order creation failed.")
                    .setParameter(2, paymentId)
                    .executeUpdate();
            audit(paymentId, null, "PAYMENT_FAILED", userId, "Gateway order creation failed.");
            updatePaymentSaga(paymentId, request.orderId(), "FAILED", "GATEWAY_ORDER", "Payment gateway order creation failed.",
                    "CANCEL".equals(paymentFailureAction) ? "ORDER_CANCEL_ATTEMPTED" : "NONE");
            enqueuePaymentOutbox("revocart.payments.v1", "PaymentFailed", paymentId.toString(),
                    Map.of("paymentId", paymentId.toString(), "orderId", request.orderId().toString(), "reason", "Gateway order creation failed."));
            if ("CANCEL".equals(paymentFailureAction)) {
                try { orderClient.cancelOrder(request.orderId(), "Payment gateway order creation failed."); }
                catch (RuntimeException ignored) { }
            }
            throw ex;
        }
        return getPurchaseOwn(userId, paymentId);
    }

    @Transactional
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
        if (payment.gatewayPaymentId() != null
                && !payment.gatewayPaymentId().equals(request.razorpayPaymentId())) {
            audit(paymentId, null, "PAYMENT_GATEWAY_MISMATCH", userId, "Gateway payment id mismatch.");
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_GATEWAY_MISMATCH",
                    "Payment does not match the verified gateway payment.");
        }
        Map<String, Object> gatewayPayment = razorpayClient.fetchPayment(request.razorpayPaymentId());
        String gwOrderId = stringValue(gatewayPayment.get("order_id"));
        if (!request.razorpayOrderId().equals(gwOrderId)) {
            audit(paymentId, null, "PAYMENT_GATEWAY_ORDER_MISMATCH", userId,
                    "gatewayOrderId=" + gwOrderId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_GATEWAY_ORDER_MISMATCH",
                    "Gateway payment does not belong to this order.");
        }
        Object gwAmountObj = gatewayPayment.get("amount");
        BigDecimal gwAmount = gwAmountObj == null ? null : new BigDecimal(String.valueOf(gwAmountObj));
        BigDecimal expectedPaise = payment.amount().multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP);
        if (gwAmount == null || gwAmount.compareTo(expectedPaise) != 0) {
            audit(paymentId, null, "PAYMENT_AMOUNT_MISMATCH", userId,
                    "expected=" + expectedPaise + ", actual=" + gwAmount);
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_AMOUNT_MISMATCH",
                    "Gateway payment amount does not match the order amount.");
        }
        String gwCurrency = stringValue(gatewayPayment.get("currency"));
        if (gwCurrency == null || !payment.currency().equalsIgnoreCase(gwCurrency)) {
            audit(paymentId, null, "PAYMENT_CURRENCY_MISMATCH", userId,
                    "expected=" + payment.currency() + ", actual=" + gwCurrency);
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_CURRENCY_MISMATCH",
                    "Gateway payment currency does not match.");
        }
        String gwStatus = stringValue(gatewayPayment.get("status"));
        boolean captured = Boolean.TRUE.equals(gatewayPayment.get("captured"))
                || "captured".equalsIgnoreCase(gwStatus);
        if ("authorized".equalsIgnoreCase(gwStatus) && !captured) {
            audit(paymentId, null, "PAYMENT_NOT_CAPTURED", userId,
                    "Payment is authorized but not captured.");
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_CAPTURED",
                    "Payment is authorized but not captured.");
        }
        if (!captured) {
            audit(paymentId, null, "PAYMENT_NOT_CAPTURED", userId,
                    "Gateway payment status=" + gwStatus);
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_CAPTURED",
                    "Payment is not captured.");
        }
        String gatewayMethod = purchaseMethodFromGateway(gatewayPayment.get("method"));
        em.createNativeQuery("""
                UPDATE purchase_payments
                SET gateway_payment_id = ?, gateway_signature = ?, gateway_reference = COALESCE(gateway_reference, ?),
                    method = COALESCE(?, method),
                    status = 'PAID_PENDING_CONFIRMATION', paid_at = COALESCE(paid_at, NOW())
                WHERE id = ? AND status IN ('PROCESSING', 'PAID_PENDING_CONFIRMATION')
                """)
                .setParameter(1, request.razorpayPaymentId())
                .setParameter(2, request.razorpaySignature())
                .setParameter(3, request.razorpayPaymentId())
                .setParameter(4, gatewayMethod)
                .setParameter(5, paymentId)
                .executeUpdate();
        audit(paymentId, null, "PAYMENT_SIGNATURE_VERIFIED", userId,
                "gatewayPaymentId=" + request.razorpayPaymentId());
        PurchasePaymentResponse confirmed = confirmVerifiedPayment(paymentId, userId, "Buyer checkout verification");
        updatePaymentSaga(paymentId, payment.orderId(), "COMPLETED", "PAYMENT_CONFIRMED", null, "NONE");
        enqueuePaymentOutbox("revocart.payments.v1", "PaymentConfirmed", paymentId.toString(),
                Map.of("paymentId", paymentId.toString(), "orderId", payment.orderId().toString(), "status", "SUCCESS"));
        return confirmed;
    }

    @Transactional
    public Map<String, Object> handleRazorpayWebhook(String rawBody, String signature) {
        if (!razorpayClient.verifyWebhookSignature(rawBody, signature)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WEBHOOK_SIGNATURE_INVALID",
                    "Webhook signature verification failed.");
        }
        Map<String, Object> envelope = parseMap(rawBody);
        String eventId = stringValue(envelope.get("id"));
        String eventType = stringValue(envelope.get("event"));
        if (eventId == null || eventId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_EVENT_ID_MISSING",
                    "Webhook event id is required.");
        }
        eventId = eventId.trim();
        if (eventType == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_EVENT_INVALID", "Webhook event type is missing.");
        }
        Long processed = singleLong(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ? AND processing_status <> 'FAILED'",
                eventId);
        if (processed != null && processed > 0) {
            return Map.of("status", "DUPLICATE", "eventId", eventId);
        }
        em.createNativeQuery("DELETE FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ? AND processing_status = 'FAILED'")
                .setParameter(1, eventId).executeUpdate();
        UUID eventRowId = UUID.randomUUID();
        try {
            em.createNativeQuery("""
                    INSERT INTO payment_webhook_events (id, provider, event_id, event_type, payload,
                                                        signature_verified, processing_status, received_at)
                    VALUES (?, 'RAZORPAY', ?, ?, ?, TRUE, 'PROCESSED', NOW())
                    """)
                    .setParameter(1, eventRowId)
                    .setParameter(2, eventId)
                    .setParameter(3, eventType)
                    .setParameter(4, rawBody)
                    .executeUpdate();
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return Map.of("status", "DUPLICATE", "eventId", eventId);
        } catch (JpaSystemException ex) {
            if (ex.getCause() instanceof org.springframework.dao.DataIntegrityViolationException) {
                return Map.of("status", "DUPLICATE", "eventId", eventId);
            }
            throw ex;
        }
        String outcome = "IGNORED";
        try {
            outcome = processWebhookEvent(eventType, envelope);
            em.createNativeQuery("""
                    UPDATE payment_webhook_events SET processing_status = ?, processed_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, outcome)
                    .setParameter(2, eventRowId)
                    .executeUpdate();
        } catch (RuntimeException ex) {
            em.createNativeQuery("""
                    UPDATE payment_webhook_events SET processing_status = 'FAILED', failure_reason = ?, processed_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, truncate(ex.getMessage(), 1000))
                    .setParameter(2, eventRowId)
                    .executeUpdate();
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
                List<Tuple> idTuples = queryTuples(
                        "SELECT id FROM purchase_payments WHERE gateway_order_id = ?", gatewayOrderId);
                List<UUID> parsed = new ArrayList<>();
                for (Tuple t : idTuples) {
                    UUID u = t.get("id", UUID.class);
                    if (u == null) {
                        Object o = t.get(0);
                        if (o instanceof UUID uu) u = uu;
                        else if (o instanceof String s) { try { u = UUID.fromString(s); } catch (IllegalArgumentException ignored) { } }
                    }
                    if (u != null) parsed.add(u);
                }
                paymentId = parsed.isEmpty() ? null : parsed.get(0);
            }
            if (paymentId == null) {
                return "IGNORED";
            }
            PurchasePaymentResponse payment = findPurchase(paymentId);
            String gatewayMethod = purchaseMethodFromGateway(entity.get("method"));
            if ("payment.captured".equals(eventType) || "order.paid".equals(eventType)) {
                if ("SUCCESS".equals(payment.status()) || "PARTIALLY_REFUNDED".equals(payment.status())
                        || "REFUNDED".equals(payment.status())) {
                    return "ALREADY_PROCESSED";
                }
                em.createNativeQuery("""
                        UPDATE purchase_payments
                        SET gateway_payment_id = COALESCE(gateway_payment_id, ?),
                            gateway_reference = COALESCE(gateway_reference, ?),
                            method = COALESCE(?, method),
                            status = 'PAID_PENDING_CONFIRMATION', paid_at = COALESCE(paid_at, NOW())
                        WHERE id = ? AND status IN ('PROCESSING', 'PAID_PENDING_CONFIRMATION', 'FAILED')
                        """)
                        .setParameter(1, gatewayPaymentId)
                        .setParameter(2, gatewayPaymentId)
                        .setParameter(3, gatewayMethod)
                        .setParameter(4, paymentId)
                        .executeUpdate();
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
                em.createNativeQuery("""
                        UPDATE purchase_payments
                        SET status = 'FAILED', failure_reason = ?, method = COALESCE(?, method), completed_at = NOW()
                        WHERE id = ? AND status IN ('PROCESSING', 'FAILED')
                        """)
                        .setParameter(1, reason == null ? "Payment failed at gateway." : reason)
                        .setParameter(2, gatewayMethod)
                        .setParameter(3, paymentId)
                        .executeUpdate();
                audit(paymentId, null, "WEBHOOK_PAYMENT_FAILED", null, "eventType=" + eventType);
                if ("CANCEL".equals(paymentFailureAction)) {
                    try { orderClient.cancelOrder(payment.orderId(), reason == null ? "Payment failed at gateway." : reason); }
                    catch (RuntimeException ignored) { }
                }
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
            List<Tuple> refundTuples = queryTuples(
                    "SELECT * FROM payment_refunds WHERE gateway_refund_id = ?", gatewayRefundId);
            List<RefundRow> refunds = new ArrayList<>();
            for (Tuple t : refundTuples) {
                refunds.add(mapRefundRow(t));
            }
            if (refunds.isEmpty() && gatewayPaymentId != null) {
                List<Tuple> joinTuples = queryTuples("""
                        SELECT r.* FROM payment_refunds r
                        JOIN purchase_payments p ON p.id = r.payment_id
                        WHERE p.gateway_payment_id = ? AND r.gateway_refund_id IS NULL
                        ORDER BY r.created_at DESC
                        """, gatewayPaymentId);
                for (Tuple t : joinTuples) {
                    refunds.add(mapRefundRow(t));
                }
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
            updatePaymentSaga(payment.id(), payment.orderId(), "FAILED", "ORDER_CONFIRMATION", ex.getMessage(), "NONE");
            enqueuePaymentOutbox("revocart.payments.v1", "PaymentConfirmationFailed", payment.id().toString(),
                    Map.of("paymentId", payment.id().toString(), "orderId", payment.orderId().toString(), "reason", String.valueOf(ex.getMessage())));
            throw ex;
        }
        em.createNativeQuery("""
                UPDATE purchase_payments
                SET status = 'SUCCESS', completed_at = COALESCE(completed_at, NOW()), failure_reason = NULL
                WHERE id = ? AND status = 'PAID_PENDING_CONFIRMATION'
                """)
                .setParameter(1, payment.id())
                .executeUpdate();
        audit(payment.id(), null, "PAYMENT_SUCCESS", userId, note);
        return findPurchase(payment.id());
    }

    @Transactional
    public RefundResponse createRefund(UUID actorId, UUID paymentId, CreateRefundRequest request) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund amount must be greater than zero.");
        }
        PurchasePaymentResponse payment = findPurchase(paymentId);
        String key = normalizeIdempotencyKey(request.idempotencyKey());
        if (key != null) {
            List<Tuple> existingTuples = queryTuples(
                    "SELECT * FROM payment_refunds WHERE payment_id = ? AND idempotency_key = ?", paymentId, key);
            List<RefundResponse> existing = new ArrayList<>();
            for (Tuple t : existingTuples) {
                existing.add(mapRefund(t));
            }
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }
        if (!"SUCCESS".equals(payment.status()) && !"PARTIALLY_REFUNDED".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_REFUNDABLE",
                    "Only successful payments can be refunded.");
        }
        BigDecimal alreadyRefunded = singleBigDecimal("""
                SELECT COALESCE(SUM(amount), 0) FROM payment_refunds
                WHERE payment_id = ? AND status IN ('PROCESSING', 'COMPLETED')
                """, paymentId);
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
            em.createNativeQuery("""
                    INSERT INTO payment_refunds (id, refund_reference, payment_id, order_id, user_id, amount, currency,
                                                reason, status, idempotency_key, created_by, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?, ?, NOW())
                    """)
                    .setParameter(1, refundId)
                    .setParameter(2, refundReference)
                    .setParameter(3, payment.id())
                    .setParameter(4, payment.orderId())
                    .setParameter(5, payment.userId())
                    .setParameter(6, amount)
                    .setParameter(7, payment.currency())
                    .setParameter(8, reason)
                    .setParameter(9, key)
                    .setParameter(10, actorId)
                    .executeUpdate();
            audit(payment.id(), refundId, "COD_REFUND_RECORDED", actorId, "amount=" + amount + ", reason=" + reason);
            return getRefundById(refundId);
        }
        if (isBlank(payment.gatewayPaymentId())) {
            throw new ApiException(HttpStatus.CONFLICT, "GATEWAY_PAYMENT_MISSING",
                    "Payment has no gateway payment reference; cannot process online refund.");
        }
        em.createNativeQuery("""
                INSERT INTO payment_refunds (id, refund_reference, payment_id, order_id, user_id, amount, currency,
                                            reason, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?, ?, NOW())
                """)
                .setParameter(1, refundId)
                .setParameter(2, refundReference)
                .setParameter(3, payment.id())
                .setParameter(4, payment.orderId())
                .setParameter(5, payment.userId())
                .setParameter(6, amount)
                .setParameter(7, payment.currency())
                .setParameter(8, reason)
                .setParameter(9, key)
                .setParameter(10, actorId)
                .executeUpdate();
        try {
            Map<String, Object> gatewayRefund = razorpayClient.createRefund(
                    payment.gatewayPaymentId(), amount, reason, refundReference);
            String gatewayRefundId = String.valueOf(gatewayRefund.get("id"));
            String gatewayStatus = stringValue(gatewayRefund.get("status"));
            if ("failed".equalsIgnoreCase(gatewayStatus)) {
                em.createNativeQuery("""
                        UPDATE payment_refunds SET status = 'FAILED', gateway_refund_id = ?,
                                                     failure_reason = 'Gateway rejected refund.', completed_at = NOW()
                        WHERE id = ?
                        """)
                        .setParameter(1, gatewayRefundId)
                        .setParameter(2, refundId)
                        .executeUpdate();
                audit(payment.id(), refundId, "REFUND_FAILED", actorId, "gatewayRefundId=" + gatewayRefundId);
            } else {
                em.createNativeQuery("""
                        UPDATE payment_refunds SET gateway_refund_id = ? WHERE id = ?
                        """)
                        .setParameter(1, gatewayRefundId)
                        .setParameter(2, refundId)
                        .executeUpdate();
                audit(payment.id(), refundId, "REFUND_INITIATED", actorId,
                        "amount=" + amount + ", gatewayRefundId=" + gatewayRefundId);
            }
        } catch (RuntimeException ex) {
            em.createNativeQuery("""
                    UPDATE payment_refunds SET status = 'FAILED', failure_reason = ?, completed_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, truncate(ex.getMessage(), 1000))
                    .setParameter(2, refundId)
                    .executeUpdate();
            audit(payment.id(), refundId, "REFUND_FAILED", actorId, "Gateway refund request failed.");
            throw ex;
        }
        return getRefundById(refundId);
    }

    @Transactional
    public RefundResponse updateRefundStatus(UUID actorId, UUID refundId, UpdateRefundStatusRequest request) {
        if (request == null || request.status() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund status is required.");
        }
        String target = request.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PROCESSING", "COMPLETED", "FAILED").contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REFUND_STATUS",
                    "Refund status must be PROCESSING, COMPLETED or FAILED.");
        }
        List<Tuple> rowTuples = queryTuples("SELECT * FROM payment_refunds WHERE id = ?", refundId);
        if (rowTuples.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "Refund was not found.");
        }
        RefundRow row = mapRefundRow(rowTuples.get(0));
        if ("COMPLETED".equals(row.status()) || "FAILED".equals(row.status())) {
            List<Tuple> rows = queryTuples("SELECT * FROM payment_refunds WHERE id = ?", refundId);
            if (rows.isEmpty()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "Refund was not found.");
            }
            return mapRefund(rows.get(0));
        }
        markRefundStatus(refundId, target, row.gatewayRefundId(), request.failureReason());
        audit(row.paymentId(), refundId, "REFUND_" + target, actorId,
                isBlank(request.note()) ? "Refund status updated to " + target : request.note().trim());
        return getRefundById(refundId);
    }

    private void startPaymentSaga(UUID paymentId, UUID orderId, String status, String step, String failureReason,
                                 String compensationStatus) {
        try {
            em.createNativeQuery("""
                    INSERT INTO payment_saga (id, payment_id, order_id, status, current_step, failure_reason,
                                             compensation_status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)
                    .setParameter(1, UUID.randomUUID())
                    .setParameter(2, paymentId)
                    .setParameter(3, orderId)
                    .setParameter(4, status)
                    .setParameter(5, step)
                    .setParameter(6, failureReason)
                    .setParameter(7, compensationStatus)
                    .executeUpdate();
        } catch (RuntimeException ignored) {
        }
    }

    private void updatePaymentSaga(UUID paymentId, UUID orderId, String status, String step, String failureReason,
                                   String compensationStatus) {
        try {
            em.createNativeQuery("""
                    UPDATE payment_saga
                    SET order_id = COALESCE(?, order_id), status = ?, current_step = ?, failure_reason = ?,
                        compensation_status = ?, updated_at = NOW()
                    WHERE payment_id = ?
                    """)
                    .setParameter(1, orderId)
                    .setParameter(2, status)
                    .setParameter(3, step)
                    .setParameter(4, failureReason)
                    .setParameter(5, compensationStatus)
                    .setParameter(6, paymentId)
                    .executeUpdate();
        } catch (RuntimeException ignored) {
        }
    }

    private void enqueuePaymentOutbox(String topic, String eventType, String aggregateId, Map<String, Object> payload) {
        try {
            String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);
            Map<String, Object> envelope = new LinkedHashMap<>();
            UUID eventId = UUID.randomUUID();
            envelope.put("eventId", eventId);
            envelope.put("eventType", eventType);
            envelope.put("eventVersion", "1.0");
            envelope.put("occurredAt", java.time.Instant.now().toString());
            envelope.put("producer", "revocart-payment-service");
            envelope.put("correlationId", correlationId);
            envelope.put("aggregateId", aggregateId);
            envelope.put("traceId", correlationId);
            envelope.put("payload", payload);
            em.createNativeQuery("""
                    INSERT INTO outbox_events (id, aggregate_id, event_type, topic, payload, status, created_at)
                    VALUES (?, ?, ?, ?, ?, 'PENDING', NOW())
                    """)
                    .setParameter(1, eventId)
                    .setParameter(2, aggregateId == null ? "" : aggregateId)
                    .setParameter(3, eventType)
                    .setParameter(4, topic)
                    .setParameter(5, objectMapper.writeValueAsString(envelope))
                    .executeUpdate();
        } catch (RuntimeException ignored) {
        }
    }

    private void markRefundStatus(UUID refundId, String status, String gatewayRefundId, String failureReason) {
        List<Tuple> rowTuples = queryTuples("SELECT * FROM payment_refunds WHERE id = ?", refundId);
        if (rowTuples.isEmpty()) {
            return;
        }
        RefundRow row = mapRefundRow(rowTuples.get(0));
        int changed = em.createNativeQuery("""
                UPDATE payment_refunds
                SET status = ?, gateway_refund_id = COALESCE(gateway_refund_id, ?), failure_reason = ?,
                    completed_at = CASE WHEN ? IN ('COMPLETED', 'FAILED') THEN COALESCE(completed_at, NOW()) ELSE completed_at END
                WHERE id = ? AND status = 'PROCESSING'
                """)
                .setParameter(1, status)
                .setParameter(2, gatewayRefundId)
                .setParameter(3, failureReason)
                .setParameter(4, status)
                .setParameter(5, refundId)
                .executeUpdate();
        if (changed > 0 && "COMPLETED".equals(status)) {
            BigDecimal completed = singleBigDecimal("""
                    SELECT COALESCE(SUM(amount), 0) FROM payment_refunds WHERE payment_id = ? AND status = 'COMPLETED'
                    """, row.paymentId());
            PurchasePaymentResponse payment = findPurchase(row.paymentId());
            String paymentStatus = completed != null && completed.compareTo(payment.amount()) >= 0
                    ? "REFUNDED" : "PARTIALLY_REFUNDED";
            em.createNativeQuery("UPDATE purchase_payments SET status = ? WHERE id = ? AND status = 'SUCCESS'")
                    .setParameter(1, paymentStatus)
                    .setParameter(2, row.paymentId())
                    .executeUpdate();
            if (changed > 0) {
                em.createNativeQuery("UPDATE purchase_payments SET status = ? WHERE id = ? AND status = 'PARTIALLY_REFUNDED'")
                        .setParameter(1, paymentStatus)
                        .setParameter(2, row.paymentId())
                        .executeUpdate();
            }
            audit(row.paymentId(), refundId, "REFUND_COMPLETED", null, "amount=" + row.amount());
            Map<String, Object> refundPayload = new LinkedHashMap<>();
            refundPayload.put("refundId", refundId.toString());
            refundPayload.put("refundReference", row.refundReference());
            refundPayload.put("paymentId", row.paymentId().toString());
            refundPayload.put("orderId", row.orderId().toString());
            refundPayload.put("amount", row.amount());
            refundPayload.put("status", "COMPLETED");
            String effectiveGatewayRefundId = row.gatewayRefundId() == null ? gatewayRefundId : row.gatewayRefundId();
            if (effectiveGatewayRefundId != null) {
                refundPayload.put("gatewayRefundId", effectiveGatewayRefundId);
            }
            enqueuePaymentOutbox("revocart.payments.v1", "RefundCompleted", refundId.toString(), refundPayload);
        } else if (changed > 0 && "FAILED".equals(status)) {
            audit(row.paymentId(), refundId, "REFUND_FAILED", null,
                    failureReason == null ? "Refund failed." : failureReason);
        }
    }

    @Transactional
    public RefundResponse createRefundInternal(InternalRefundRequest request) {
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Refund payment and amount are required.");
        }
        UUID paymentId = request.paymentId();
        if (paymentId == null && request.orderId() != null) {
            List<Tuple> idTuples = queryTuples("""
                    SELECT id FROM purchase_payments
                    WHERE order_id = ? AND status IN ('SUCCESS', 'PARTIALLY_REFUNDED')
                    ORDER BY created_at DESC
                    """, request.orderId());
            List<UUID> parsed = new ArrayList<>();
            for (Tuple t : idTuples) {
                UUID u = t.get("id", UUID.class);
                if (u == null) {
                    Object o = t.get(0);
                    if (o instanceof UUID uu) u = uu;
                    else if (o instanceof String s) { try { u = UUID.fromString(s); } catch (IllegalArgumentException ignored) { } }
                }
                if (u != null) parsed.add(u);
            }
            paymentId = parsed.isEmpty() ? null : parsed.get(0);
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
        List<Tuple> rows = queryTuples(
                "SELECT * FROM payment_refunds WHERE payment_id = ? ORDER BY created_at DESC", paymentId);
        List<RefundResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(mapRefund(t));
        }
        return out;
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
        Long total = singleLong("SELECT COUNT(*) FROM payment_refunds" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery(
                "SELECT * FROM payment_refunds" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            q.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<RefundResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(mapRefund(t));
        }
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public List<PaymentAuditResponse> listAudit(UUID paymentId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        List<Tuple> rows;
        if (paymentId != null) {
            rows = queryTuples("""
                    SELECT * FROM payment_audit_logs WHERE payment_id = ?
                    ORDER BY created_at DESC LIMIT ? OFFSET ?
                    """, paymentId, safeSize, safePage * safeSize);
        } else {
            rows = queryTuples("""
                    SELECT * FROM payment_audit_logs ORDER BY created_at DESC LIMIT ? OFFSET ?
                    """, safeSize, safePage * safeSize);
        }
        List<PaymentAuditResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(mapAudit(t));
        }
        return out;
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
        Query byMethodQuery = em.createNativeQuery("""
                SELECT method, status, COUNT(*) AS payment_count, COALESCE(SUM(amount), 0) AS amount
                FROM purchase_payments WHERE 1 = 1
                """ + dateClause + " GROUP BY method, status ORDER BY method, status", Tuple.class);
        for (int i = 0; i < params.size(); i++) {
            byMethodQuery.setParameter(i + 1, params.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> byMethodRows = byMethodQuery.getResultList();
        List<Map<String, Object>> byMethod = new ArrayList<>();
        for (Tuple t : byMethodRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("method", t.get("method", String.class));
            row.put("status", t.get("status", String.class));
            row.put("paymentCount", ((Number) t.get("payment_count")).longValue());
            row.put("amount", t.get("amount", BigDecimal.class));
            byMethod.add(row);
        }
        BigDecimal collected = singleBigDecimal("""
                SELECT COALESCE(SUM(amount), 0) FROM purchase_payments
                WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')
                """ + dateClause, params.toArray());
        BigDecimal refunds = singleBigDecimal("""
                SELECT COALESCE(SUM(amount), 0) FROM payment_refunds
                WHERE status IN ('PROCESSING', 'COMPLETED')
                """ + dateClause, params.toArray());
        Long mismatches = singleLong("""
                SELECT COUNT(*) FROM purchase_payments
                WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED') AND method <> 'COD'
                  AND gateway_payment_id IS NULL
                """ + dateClause, params.toArray());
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
        Long total = singleLong("SELECT COUNT(*) FROM purchase_payments" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery(
                "SELECT * FROM purchase_payments" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            q.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<PurchasePaymentResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(mapPurchase(t));
        }
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public PurchasePaymentResponse getPurchaseOwn(UUID userId, UUID id) {
        List<Tuple> rows = queryTuples(
                "SELECT * FROM purchase_payments WHERE id = ? AND user_id = ?", id, userId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return mapPurchase(rows.get(0));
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
        Long total = singleLong("SELECT COUNT(*) FROM selling_payments" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery(
                "SELECT * FROM selling_payments" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            q.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<SellingPaymentResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(mapSelling(t));
        }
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
        em.createNativeQuery("""
                INSERT INTO selling_payments (id, payment_reference, selling_request_id, selling_request_reference,
                                              customer_id, amount, currency, method, status, provider_reference,
                                              failure_reason, recorded_by, created_at, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), ?)
                """)
                .setParameter(1, id)
                .setParameter(2, paymentReference)
                .setParameter(3, request.sellingRequestId())
                .setParameter(4, request.sellingRequestReference())
                .setParameter(5, request.customerId())
                .setParameter(6, amount)
                .setParameter(7, currency)
                .setParameter(8, method)
                .setParameter(9, outcome)
                .setParameter(10, providerReference)
                .setParameter(11, outcome.equals("FAILED") ? (request.failureReason() == null ? "Payment failed." : request.failureReason()) : null)
                .setParameter(12, request.recordedBy())
                .setParameter(13, outcome.equals("COMPLETED") ? Timestamp.from(Instant.now()) : null)
                .executeUpdate();
        return getSellingById(id);
    }

    @Transactional(readOnly = true)
    public List<SellingPaymentResponse> listSellingForRequestInternal(UUID requestId) {
        List<Tuple> rows = queryTuples(
                "SELECT * FROM selling_payments WHERE selling_request_id = ? ORDER BY created_at DESC", requestId);
        List<SellingPaymentResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(mapSelling(t));
        }
        return out;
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
        Long total = singleLong("SELECT COUNT(*) FROM (" + sql + ") c", params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery(sql + " ORDER BY p.created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            q.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<AdminPaymentRow> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(new AdminPaymentRow(
                    t.get("id", UUID.class), t.get("payment_type", String.class),
                    t.get("payment_reference", String.class), t.get("user_id", UUID.class),
                    t.get("related_id", UUID.class), t.get("related_reference", String.class),
                    t.get("amount", BigDecimal.class), t.get("currency", String.class), t.get("method", String.class),
                    t.get("status", String.class), t.get("provider_reference", String.class), t.get("failure_reason", String.class),
                    toInstant(t.get("created_at")), toInstant(t.get("completed_at"))));
        }
        return page(content, safePage, safeSize, totalElements);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        BigDecimal purchaseRevenue = singleBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM purchase_payments WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')");
        BigDecimal refunded = singleBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM payment_refunds WHERE status = 'COMPLETED'");
        Long purchaseCount = singleLong(
                "SELECT COUNT(*) FROM purchase_payments WHERE status IN ('SUCCESS', 'PARTIALLY_REFUNDED', 'REFUNDED')");
        Long purchaseFailed = singleLong(
                "SELECT COUNT(*) FROM purchase_payments WHERE status = 'FAILED'");
        Long codPending = singleLong(
                "SELECT COUNT(*) FROM purchase_payments WHERE status = 'PENDING_COD'");
        BigDecimal sellingPaid = singleBigDecimal(
                "SELECT COALESCE(SUM(amount), 0) FROM selling_payments WHERE status = 'COMPLETED'");
        Long sellingCompletedCount = singleLong(
                "SELECT COUNT(*) FROM selling_payments WHERE status = 'COMPLETED'");
        Long sellingFailedCount = singleLong(
                "SELECT COUNT(*) FROM selling_payments WHERE status = 'FAILED'");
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

    public Map<String, Object> getPaymentStatusByOrder(UUID orderId) {
        Map<String, Object> result = new LinkedHashMap<>();
        String paymentStatus = null;
        List<Tuple> paymentRows = queryTuples(
                "SELECT status FROM purchase_payments WHERE order_id = ? ORDER BY created_at DESC LIMIT 1", orderId);
        if (!paymentRows.isEmpty()) {
            paymentStatus = paymentRows.get(0).get("status", String.class);
        }
        result.put("paymentStatus", paymentStatus);

        String refundStatus = "NOT_REQUESTED";
        List<Tuple> refundRows = queryTuples(
                "SELECT status FROM payment_refunds WHERE order_id = ? ORDER BY created_at DESC", orderId);
        if (!refundRows.isEmpty()) {
            boolean pending = false;
            boolean completed = false;
            for (Tuple r : refundRows) {
                String s = r.get("status", String.class);
                if (s != null && (s.equalsIgnoreCase("PROCESSING") || s.equalsIgnoreCase("PENDING"))) {
                    pending = true;
                }
                if (s != null && s.equalsIgnoreCase("COMPLETED")) {
                    completed = true;
                }
            }
            if (pending) {
                refundStatus = "PENDING";
            } else if (completed) {
                refundStatus = "REFUNDED";
            } else {
                refundStatus = refundRows.get(0).get("status", String.class);
            }
        }
        result.put("refundStatus", refundStatus);
        return result;
    }

    private PurchasePaymentResponse findPurchase(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM purchase_payments WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return mapPurchase(rows.get(0));
    }

    private RefundResponse getRefundById(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM payment_refunds WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "Refund was not found.");
        }
        return mapRefund(rows.get(0));
    }

    private SellingPaymentResponse getSellingById(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM selling_payments WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        }
        return mapSelling(rows.get(0));
    }

    private PurchasePaymentResponse mapPurchase(Tuple t) {
        String gatewayOrderId = t.get("gateway_order_id", String.class);
        String gatewayPaymentId = t.get("gateway_payment_id", String.class);
        return new PurchasePaymentResponse(
                t.get("id", UUID.class), t.get("payment_reference", String.class),
                t.get("order_id", UUID.class), t.get("order_number", String.class),
                t.get("user_id", UUID.class), t.get("amount", BigDecimal.class), t.get("currency", String.class),
                t.get("method", String.class), t.get("status", String.class), t.get("gateway_reference", String.class),
                t.get("failure_reason", String.class), toInstant(t.get("created_at")),
                toInstant(t.get("completed_at")),
                gatewayOrderId, gatewayPaymentId, "COD".equals(t.get("method", String.class)) ? null : razorpayClient.keyId());
    }

    private RefundRow mapRefundRow(Tuple t) {
        return new RefundRow(
                t.get("id", UUID.class), t.get("refund_reference", String.class),
                t.get("payment_id", UUID.class), t.get("order_id", UUID.class),
                t.get("user_id", UUID.class), t.get("amount", BigDecimal.class), t.get("currency", String.class),
                t.get("reason", String.class), t.get("status", String.class), t.get("gateway_refund_id", String.class),
                t.get("failure_reason", String.class), toInstant(t.get("created_at")),
                toInstant(t.get("completed_at")));
    }

    private RefundResponse mapRefund(Tuple t) {
        RefundRow row = mapRefundRow(t);
        return new RefundResponse(row.id(), row.refundReference(), row.paymentId(), row.orderId(), row.userId(),
                row.amount(), row.currency(), row.reason(), row.status(), row.gatewayRefundId(),
                row.failureReason(), row.createdAt(), row.completedAt());
    }

    private SellingPaymentResponse mapSelling(Tuple t) {
        return new SellingPaymentResponse(
                t.get("id", UUID.class), t.get("payment_reference", String.class),
                t.get("selling_request_id", UUID.class), t.get("selling_request_reference", String.class),
                t.get("customer_id", UUID.class), t.get("amount", BigDecimal.class), t.get("currency", String.class),
                t.get("method", String.class), t.get("status", String.class), t.get("provider_reference", String.class),
                t.get("failure_reason", String.class), toInstant(t.get("created_at")),
                toInstant(t.get("completed_at")));
    }

    private PaymentAuditResponse mapAudit(Tuple t) {
        return new PaymentAuditResponse(
                t.get("id", UUID.class), t.get("payment_id", UUID.class),
                t.get("refund_id", UUID.class), t.get("action", String.class),
                t.get("actor_id", UUID.class), t.get("details", String.class),
                toInstant(t.get("created_at")));
    }

    private void audit(UUID paymentId, UUID refundId, String action, UUID actorId, String details) {
        em.createNativeQuery("""
                INSERT INTO payment_audit_logs (id, payment_id, refund_id, action, actor_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, paymentId)
                .setParameter(3, refundId)
                .setParameter(4, action)
                .setParameter(5, actorId)
                .setParameter(6, truncate(details, 2000))
                .executeUpdate();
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

    private String purchaseMethodFromGateway(Object value) {
        String raw = stringValue(value);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String method = raw.trim().toUpperCase(Locale.ROOT);
        return ONLINE_METHODS.contains(method) ? method : null;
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

    private Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant i) {
            return i;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof java.time.OffsetDateTime odt) {
            return odt.toInstant();
        }
        if (value instanceof java.time.ZonedDateTime zdt) {
            return zdt.toInstant();
        }
        if (value instanceof java.time.LocalDateTime ldt) {
            return ldt.atZone(java.time.ZoneOffset.UTC).toInstant();
        }
        return null;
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

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return q.getResultList();
    }

    @SuppressWarnings("unchecked")
    private List<Object> scalarList(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return q.getResultList();
    }

    private Long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private BigDecimal singleBigDecimal(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        Object c = q.getSingleResult();
        if (c == null) {
            return BigDecimal.ZERO;
        }
        if (c instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(c));
    }

    private record RefundRow(UUID id, String refundReference, UUID paymentId, UUID orderId, UUID userId,
                             BigDecimal amount, String currency, String reason, String status,
                             String gatewayRefundId, String failureReason, Instant createdAt, Instant completedAt) {
    }
}
