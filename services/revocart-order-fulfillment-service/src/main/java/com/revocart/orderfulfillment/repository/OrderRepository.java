package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.dto.request.CreateOrderRequest;
import com.revocart.orderfulfillment.dto.request.OrderItemRequest;
import com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest;
import com.revocart.orderfulfillment.dto.request.ShippingAddress;
import com.revocart.orderfulfillment.dto.request.UpdateStatusRequest;
import com.revocart.orderfulfillment.dto.response.OrderHistoryResponse;
import com.revocart.orderfulfillment.dto.response.OrderItemResponse;
import com.revocart.orderfulfillment.dto.response.OrderResponse;
import com.revocart.orderfulfillment.dto.response.OrderSummary;
import com.revocart.orderfulfillment.dto.response.PageResponse;

import com.revocart.orderfulfillment.client.InventoryInternalClient;
import com.revocart.orderfulfillment.client.NotificationInternalClient;
import com.revocart.orderfulfillment.client.PaymentInternalClient;
import com.revocart.orderfulfillment.exception.ApiException;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class OrderRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EntityManager em;
    private final InventoryInternalClient inventoryClient;
    private final NotificationInternalClient notificationClient;
    private final PaymentInternalClient paymentClient;

    public OrderRepository(EntityManager em,
                        InventoryInternalClient inventoryClient,
                        NotificationInternalClient notificationClient,
                        PaymentInternalClient paymentClient) {
        this.em = em;
        this.inventoryClient = inventoryClient;
        this.notificationClient = notificationClient;
        this.paymentClient = paymentClient;
    }

    @Transactional
    public OrderResponse createInternal(CreateOrderRequest request) {
        return createInternal(request, null);
    }

    @Transactional
    public OrderResponse createInternal(CreateOrderRequest request, String idempotencyKey) {
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String requestHash = request == null ? "" : requestHash(request);
        UUID idempotencyRowId = null;
        if (normalizedKey != null && request != null && request.userId() != null) {
            List<Tuple> existing = queryTuples(
                    "SELECT * FROM order_idempotency WHERE user_id = ? AND idempotency_key = ?",
                    request.userId(), normalizedKey);
            if (!existing.isEmpty()) {
                Tuple row = existing.get(0);
                if (!requestHash.equals(row.get("request_hash", String.class))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used with a different order request.");
                }
                if ("COMPLETED".equals(row.get("status", String.class)) && row.get("order_id", UUID.class) != null) {
                    return loadOrder(row.get("order_id", UUID.class), null);
                }
                if ("IN_PROGRESS".equals(row.get("status", String.class))) {
                    throw new ApiException(HttpStatus.CONFLICT, "ORDER_IN_PROGRESS",
                            "Order creation with this idempotency key is already in progress.");
                }
                idempotencyRowId = row.get("id", UUID.class);
                em.createNativeQuery("UPDATE order_idempotency SET status = 'IN_PROGRESS', updated_at = NOW() WHERE id = ?")
                        .setParameter(1, idempotencyRowId).executeUpdate();
            } else {
                idempotencyRowId = UUID.randomUUID();
                em.createNativeQuery("""
                        INSERT INTO order_idempotency (id, user_id, idempotency_key, request_hash, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'IN_PROGRESS', NOW(), NOW())
                        """)
                        .setParameter(1, idempotencyRowId)
                        .setParameter(2, request.userId())
                        .setParameter(3, normalizedKey)
                        .setParameter(4, requestHash)
                        .executeUpdate();
            }
        }

        try {
            return createInternalBody(request, idempotencyRowId);
        } catch (RuntimeException ex) {
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }
    }

    @Transactional
    private OrderResponse createInternalBody(CreateOrderRequest request, UUID idempotencyRowId) {
        if (request.userId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Customer is required.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "At least one order item is required.");
        }
        ShippingAddress address = request.shippingAddress();
        if (address == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Shipping address is required.");
        }
        String reservationReference = blankToNull(request.reservationReference());
        if (reservationReference != null && reservationReference.length() > 64) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Reservation reference must be 64 characters or fewer.");
        }
        BigDecimal computedSubtotal = BigDecimal.ZERO;
        List<OrderItemRow> rows = new ArrayList<>();
        for (OrderItemRequest item : request.items()) {
            if (item.productId() == null || item.quantity() == null || item.quantity() < 1
                    || item.unitPrice() == null || item.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid order item.");
            }
            BigDecimal lineTotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            computedSubtotal = computedSubtotal.add(lineTotal);
            rows.add(new OrderItemRow(UUID.randomUUID(), item.productId(), item.sku(), item.name(),
                    item.imageUrl(), item.productType(), item.unitPrice(), item.quantity(), lineTotal,
                    blankToNull(item.hsnSac()), item.gstRate(), blankToNull(item.category())));
        }
        computedSubtotal = computedSubtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal shipping = request.shippingFee() == null ? BigDecimal.ZERO
                : request.shippingFee().setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountAmount = request.discountAmount() == null ? BigDecimal.ZERO
                : request.discountAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal couponDiscountAmount = request.couponDiscountAmount() == null ? BigDecimal.ZERO
                : request.couponDiscountAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxAmount = request.taxAmount() == null ? BigDecimal.ZERO
                : request.taxAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal cgstAmount = request.cgstAmount() == null ? BigDecimal.ZERO
                : request.cgstAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal sgstAmount = request.sgstAmount() == null ? BigDecimal.ZERO
                : request.sgstAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal igstAmount = request.igstAmount() == null ? BigDecimal.ZERO
                : request.igstAmount().setScale(2, RoundingMode.HALF_UP);
        if (shipping.compareTo(BigDecimal.ZERO) < 0 || discountAmount.compareTo(BigDecimal.ZERO) < 0
                || couponDiscountAmount.compareTo(BigDecimal.ZERO) < 0 || taxAmount.compareTo(BigDecimal.ZERO) < 0
                || cgstAmount.compareTo(BigDecimal.ZERO) < 0 || sgstAmount.compareTo(BigDecimal.ZERO) < 0
                || igstAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Shipping, discount and tax amounts cannot be negative.");
        }
        if (cgstAmount.add(sgstAmount).add(igstAmount).compareTo(taxAmount) != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TAX_SPLIT_MISMATCH",
                    "CGST, SGST and IGST must add up to the total tax amount.");
        }
        if (discountAmount.compareTo(computedSubtotal) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DISCOUNT_EXCEEDS_SUBTOTAL",
                    "Discount cannot exceed the order subtotal.");
        }
        BigDecimal total = computedSubtotal.subtract(discountAmount).add(taxAmount).add(shipping)
                .setScale(2, RoundingMode.HALF_UP);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Order total cannot be negative.");
        }
        if (request.subtotal() != null && request.subtotal().compareTo(computedSubtotal) != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOTAL_MISMATCH", "Order subtotal does not match item totals.");
        }
        if (request.total() != null && request.total().compareTo(total) != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOTAL_MISMATCH", "Order total does not match item totals.");
        }
        String fulfillmentMode = request.fulfillmentMode() == null || request.fulfillmentMode().isBlank()
                ? "DELIVERY" : request.fulfillmentMode().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DELIVERY", "PICKUP").contains(fulfillmentMode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Fulfillment mode must be DELIVERY or PICKUP.");
        }

        UUID orderId = UUID.randomUUID();
        String orderNumber = "RC-ORD-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        String currency = request.currency() == null || request.currency().isBlank() ? "INR" : request.currency();

        em.createNativeQuery("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, shipping_fee, total, currency,
                                    reservation_reference, ship_full_name, ship_phone, ship_line1, ship_line2,
                                    ship_city, ship_state, ship_pincode, discount_amount, coupon_discount_amount,
                                    tax_amount, cgst_amount, sgst_amount, igst_amount, coupon_code,
                                    fulfillment_mode, store_id, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, orderId).setParameter(2, orderNumber).setParameter(3, request.userId())
                .setParameter(4, computedSubtotal).setParameter(5, shipping).setParameter(6, total)
                .setParameter(7, currency).setParameter(8, reservationReference)
                .setParameter(9, address.fullName()).setParameter(10, address.phone())
                .setParameter(11, address.line1()).setParameter(12, blankToNull(address.line2()))
                .setParameter(13, address.city()).setParameter(14, address.state()).setParameter(15, address.pincode())
                .setParameter(16, discountAmount).setParameter(17, couponDiscountAmount).setParameter(18, taxAmount)
                .setParameter(19, cgstAmount).setParameter(20, sgstAmount).setParameter(21, igstAmount)
                .setParameter(22, blankToNull(request.couponCode())).setParameter(23, fulfillmentMode)
                .setParameter(24, request.storeId())
                .executeUpdate();
        for (OrderItemRow row : rows) {
            em.createNativeQuery("""
                    INSERT INTO order_items (id, order_id, product_id, sku, name, image_url, product_type,
                                             unit_price, quantity, line_total, hsn_sac, gst_rate, category)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, row.id()).setParameter(2, orderId).setParameter(3, row.productId())
                    .setParameter(4, row.sku()).setParameter(5, row.name()).setParameter(6, row.imageUrl())
                    .setParameter(7, row.productType()).setParameter(8, row.unitPrice()).setParameter(9, row.quantity())
                    .setParameter(10, row.lineTotal()).setParameter(11, row.hsnSac()).setParameter(12, row.gstRate())
                    .setParameter(13, row.category())
                    .executeUpdate();
        }
        insertHistory(orderId, null, "PENDING_PAYMENT", request.userId(), "BUYER", "Order placed.");
        if (idempotencyRowId != null) {
            em.createNativeQuery("""
                    UPDATE order_idempotency SET status = 'COMPLETED', order_id = ?, updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, orderId).setParameter(2, idempotencyRowId).executeUpdate();
        }
        return loadOrder(orderId, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummary> listOwn(UUID userId, String status, String query, int page, int size) {
        return list(userId, status, query, page, size);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOwn(UUID userId, UUID orderId) {
        return loadOrder(orderId, userId);
    }

    @Transactional(readOnly = true)
    public OrderResponse getInternal(UUID orderId) {
        return loadOrder(orderId, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummary> listAdmin(String status, String query, int page, int size) {
        return list(null, status, query, page, size);
    }

    @Transactional(readOnly = true)
    public OrderResponse getAdmin(UUID orderId) {
        return loadOrder(orderId, null);
    }

    @Transactional
    public OrderResponse markPaymentConfirmedInternal(UUID orderId, PaymentConfirmationRequest request) {
        OrderRow order = loadRow(orderId);
        if ("CONFIRMED".equals(order.status()) || "PACKED".equals(order.status())
                || "SHIPPED".equals(order.status()) || "DELIVERED".equals(order.status())) {
            return loadOrder(orderId, null);
        }
        if (!"PENDING_PAYMENT".equals(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
                    "Order cannot be confirmed from status " + order.status() + ".");
        }
        em.createNativeQuery("UPDATE orders SET status = 'CONFIRMED', updated_at = NOW() WHERE id = ?")
                .setParameter(1, orderId).executeUpdate();
        inventoryClient.commitReservation(order.reservationReference(),
                "Payment confirmed for order " + order.orderNumber() + ".");
        insertHistory(orderId, "PENDING_PAYMENT", "CONFIRMED", request.actorId(), "SYSTEM",
                "Payment received" + (request.paymentReference() == null || request.paymentReference().isBlank()
                        ? "." : " (" + request.paymentReference() + ")."));
        notificationClient.notifyUser(order.userId(), "ORDER_CONFIRMED", "Order confirmed",
                "Your order " + order.orderNumber() + " has been confirmed.", "ORDER", orderId);
        return loadOrder(orderId, null);
    }

    @Transactional
    public OrderResponse cancelOwn(UUID userId, UUID orderId) {
        OrderRow order = loadRow(orderId);
        if (!order.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        if (!Set.of("PENDING_PAYMENT", "CONFIRMED").contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
                    "Order cannot be cancelled in status " + order.status() + ".");
        }
        inventoryClient.releaseReservation(order.reservationReference(),
                "Order cancelled by customer (" + order.orderNumber() + ").");
        em.createNativeQuery("UPDATE orders SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?")
                .setParameter(1, orderId).executeUpdate();
        insertHistory(orderId, order.status(), "CANCELLED", userId, "BUYER", "Order cancelled by customer.");
        return loadOrder(orderId, userId);
    }

    @Transactional
    public OrderResponse cancelInternal(UUID orderId, UUID actorId, String reason) {
        OrderRow order = loadRow(orderId);
        if ("CANCELLED".equals(order.status())) {
            return loadOrder(orderId, null);
        }
        if (!Set.of("PENDING_PAYMENT", "CONFIRMED").contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
                    "Order cannot be cancelled in status " + order.status() + ".");
        }
        inventoryClient.releaseReservation(order.reservationReference(),
                "Order cancelled by payment failure (" + order.orderNumber() + ").");
        em.createNativeQuery("UPDATE orders SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?")
                .setParameter(1, orderId).executeUpdate();
        String note = (reason == null || reason.isBlank()) ? "Order cancelled due to payment failure."
                : "Order cancelled due to payment failure: " + reason.trim();
        insertHistory(orderId, order.status(), "CANCELLED", actorId, "SYSTEM", note);
        return loadOrder(orderId, null);
    }

    @Transactional
    public OrderResponse adminUpdateStatus(UUID actorId, UUID orderId, UpdateStatusRequest request) {
        OrderRow order = loadRow(orderId);
        String target = request.targetStatus() == null ? "" : request.targetStatus().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CONFIRMED", "PACKED", "SHIPPED", "DELIVERED", "CANCELLED").contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_STATUS", "Unsupported order status.");
        }
        if (target.equals(order.status())) {
            return loadOrder(orderId, null);
        }
        boolean valid = switch (order.status()) {
            case "PENDING_PAYMENT" -> target.equals("CANCELLED");
            case "CONFIRMED" -> target.equals("PACKED") || target.equals("CANCELLED");
            case "PACKED" -> target.equals("SHIPPED");
            case "SHIPPED" -> target.equals("DELIVERED");
            default -> false;
        };
        if (!valid) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
                    "Cannot move order from " + order.status() + " to " + target + ".");
        }
        if (target.equals("CANCELLED")) {
            inventoryClient.releaseReservation(order.reservationReference(),
                    "Order cancelled by admin (" + order.orderNumber() + ").");
        }
        em.createNativeQuery("UPDATE orders SET status = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, target).setParameter(2, orderId).executeUpdate();
        String note = request.note() == null || request.note().isBlank()
                ? "Order status updated to " + target + "." : request.note().trim();
        insertHistory(orderId, order.status(), target, actorId, "ADMIN", note);
        notificationClient.notifyUser(order.userId(), "ORDER_" + target, "Order " + order.orderNumber() + " updated",
                "Your order is now " + target + ".", "ORDER", orderId);
        return loadOrder(orderId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        long total = count("SELECT COUNT(*) FROM orders", null);
        Map<String, Long> byStatus = new java.util.LinkedHashMap<>();
        for (String status : List.of("PENDING_PAYMENT", "CONFIRMED", "PACKED", "SHIPPED", "DELIVERED", "CANCELLED")) {
            byStatus.put(status, count("SELECT COUNT(*) FROM orders WHERE status = ?", status));
        }
        BigDecimal revenue = singleBigDecimal("""
                SELECT COALESCE(SUM(total), 0) FROM orders
                WHERE status IN ('CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED')
                """);
        BigDecimal pending = singleBigDecimal("""
                SELECT COALESCE(SUM(total), 0) FROM orders WHERE status = 'PENDING_PAYMENT'
                """);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("totalOrders", total);
        result.put("statusCounts", byStatus);
        result.put("paidOrders", byStatus.get("CONFIRMED") + byStatus.get("PACKED")
                + byStatus.get("SHIPPED") + byStatus.get("DELIVERED"));
        result.put("paidRevenue", revenue == null ? BigDecimal.ZERO : revenue);
        result.put("pendingPaymentAmount", pending == null ? BigDecimal.ZERO : pending);
        return result;
    }

    private PageResponse<OrderSummary> list(UUID userId, String status, String query, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (userId != null) {
            where.append(" AND o.user_id = ?");
            params.add(userId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND o.status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (LOWER(o.order_number) LIKE ? OR LOWER(o.ship_full_name) LIKE ? OR LOWER(o.ship_city) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        Long total = singleLong("SELECT COUNT(*) FROM orders o" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery("""
                SELECT o.id, o.order_number, o.user_id, o.status, o.total, o.currency, o.created_at, o.updated_at,
                       (SELECT COUNT(*) FROM order_items oi WHERE oi.order_id = o.id) AS item_count
                FROM orders o
                """ + where + " ORDER BY o.created_at DESC LIMIT ? OFFSET ?", Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) {
            q.setParameter(i + 1, pageParams.get(i));
        }
        @SuppressWarnings("unchecked")
        List<Tuple> rows = q.getResultList();
        List<OrderSummary> content = new ArrayList<>();
        for (Tuple t : rows) {
            UUID orderId = t.get("id", UUID.class);
            Map<String, Object> paymentData = paymentClient.getPaymentStatusByOrder(orderId);
            String paymentStatus = paymentData.get("paymentStatus") == null ? null
                    : String.valueOf(paymentData.get("paymentStatus"));
            String refundStatus = paymentData.get("refundStatus") == null ? null
                    : String.valueOf(paymentData.get("refundStatus"));
            content.add(new OrderSummary(
                    orderId,
                    t.get("order_number", String.class),
                    t.get("user_id", UUID.class),
                    t.get("status", String.class),
                    t.get("total", BigDecimal.class),
                    t.get("currency", String.class),
                    ((Number) t.get("item_count")).intValue(),
                    toInstant(t.get("created_at")),
                    toInstant(t.get("updated_at")),
                    paymentStatus,
                    refundStatus
            ));
        }
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    private OrderResponse loadOrder(UUID orderId, UUID ownerFilter) {
        List<Tuple> orders = queryTuples("SELECT * FROM orders WHERE id = ?", orderId);
        if (orders.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        Tuple t = orders.get(0);
        if (ownerFilter != null && !ownerFilter.equals(t.get("user_id", UUID.class))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        UUID id = t.get("id", UUID.class);
        List<Tuple> itemRows = queryTuples(
                "SELECT * FROM order_items WHERE order_id = ? ORDER BY name ASC", id);
        List<OrderItemResponse> items = new ArrayList<>();
        for (Tuple ir : itemRows) {
            items.add(new OrderItemResponse(
                    ir.get("id", UUID.class), ir.get("product_id", UUID.class),
                    ir.get("sku", String.class), ir.get("name", String.class), ir.get("image_url", String.class),
                    ir.get("product_type", String.class), ir.get("unit_price", BigDecimal.class),
                    ((Number) ir.get("quantity")).intValue(), ir.get("line_total", BigDecimal.class),
                    ir.get("category", String.class)));
        }
        List<Tuple> histRows = queryTuples(
                "SELECT * FROM order_status_history WHERE order_id = ? ORDER BY occurred_at ASC", id);
        List<OrderHistoryResponse> timeline = new ArrayList<>();
        for (Tuple hr : histRows) {
            timeline.add(new OrderHistoryResponse(
                    hr.get("id", UUID.class), hr.get("from_status", String.class), hr.get("to_status", String.class),
                    hr.get("actor_id", UUID.class), hr.get("actor_role", String.class), hr.get("note", String.class),
                    toInstant(hr.get("occurred_at"))));
        }
        Map<String, Object> paymentData = paymentClient.getPaymentStatusByOrder(id);
        String paymentStatus = paymentData.get("paymentStatus") == null ? null
                : String.valueOf(paymentData.get("paymentStatus"));
        String refundStatus = paymentData.get("refundStatus") == null ? null
                : String.valueOf(paymentData.get("refundStatus"));
        return new OrderResponse(
                id,
                t.get("order_number", String.class),
                t.get("user_id", UUID.class),
                t.get("status", String.class),
                t.get("subtotal", BigDecimal.class),
                t.get("shipping_fee", BigDecimal.class),
                t.get("total", BigDecimal.class),
                t.get("currency", String.class),
                t.get("reservation_reference", String.class),
                new ShippingAddress(t.get("ship_full_name", String.class), t.get("ship_phone", String.class),
                        t.get("ship_line1", String.class), t.get("ship_line2", String.class),
                        t.get("ship_city", String.class), t.get("ship_state", String.class),
                        t.get("ship_pincode", String.class)),
                items,
                timeline,
                toInstant(t.get("created_at")),
                toInstant(t.get("updated_at")),
                t.get("discount_amount", BigDecimal.class),
                t.get("coupon_discount_amount", BigDecimal.class),
                t.get("tax_amount", BigDecimal.class),
                t.get("cgst_amount", BigDecimal.class),
                t.get("sgst_amount", BigDecimal.class),
                t.get("igst_amount", BigDecimal.class),
                t.get("coupon_code", String.class),
                t.get("fulfillment_mode", String.class),
                t.get("store_id", UUID.class),
                paymentStatus,
                refundStatus
        );
    }

    private OrderRow loadRow(UUID orderId) {
        List<Tuple> rows = queryTuples("""
                SELECT id, order_number, user_id, status, reservation_reference
                FROM orders WHERE id = ?
                """, orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        Tuple t = rows.get(0);
        return new OrderRow(
                t.get("id", UUID.class),
                t.get("order_number", String.class),
                t.get("user_id", UUID.class),
                t.get("status", String.class),
                t.get("reservation_reference", String.class));
    }

    private void insertHistory(UUID orderId, String from, String to, UUID actorId, String actorRole, String note) {
        em.createNativeQuery("""
                INSERT INTO order_status_history (id, order_id, from_status, to_status, actor_id, actor_role, note, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, orderId).setParameter(3, from)
                .setParameter(4, to).setParameter(5, actorId).setParameter(6, actorRole).setParameter(7, note)
                .executeUpdate();
    }

    private void markIdempotencyFailed(UUID id) {
        if (id != null) {
            em.createNativeQuery("UPDATE order_idempotency SET status = 'FAILED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, id).executeUpdate();
        }
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String normalized = key.trim();
        if (normalized.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Idempotency-Key must be 120 characters or fewer.");
        }
        return normalized;
    }

    private String requestHash(CreateOrderRequest request) {
        StringBuilder source = new StringBuilder();
        source.append(request.userId()).append('|');
        source.append(request.reservationReference() == null ? "" : request.reservationReference()).append('|');
        source.append(request.currency() == null ? "" : request.currency()).append('|');
        source.append(request.fulfillmentMode() == null ? "" : request.fulfillmentMode()).append('|');
        source.append(request.total() == null ? "" : request.total()).append('|');
        if (request.items() != null) {
            for (OrderItemRequest item : request.items()) {
                source.append(item.productId()).append(':').append(item.quantity()).append(':')
                        .append(item.unitPrice()).append(';');
            }
        }
        try {
            return java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256")
                            .digest(source.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash order request.", ex);
        }
    }

    private long count(String sql, Object param) {
        return param == null ? singleLong(sql) : singleLong(sql, param);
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

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record OrderRow(UUID id, String orderNumber, UUID userId, String status,
                            String reservationReference) {
    }

    private record OrderItemRow(UUID id, UUID productId, String sku, String name, String imageUrl,
                                String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal,
                                String hsnSac, BigDecimal gstRate, String category) {
    }
}
