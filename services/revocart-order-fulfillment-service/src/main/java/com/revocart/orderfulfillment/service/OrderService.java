package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.client.InventoryInternalClient;
import com.revocart.orderfulfillment.client.NotificationInternalClient;
import com.revocart.orderfulfillment.exception.ApiException;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OrderService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final JdbcTemplate jdbc;
    private final InventoryInternalClient inventoryClient;
    private final NotificationInternalClient notificationClient;

    public OrderService(JdbcTemplate jdbc,
                        InventoryInternalClient inventoryClient,
                        NotificationInternalClient notificationClient) {
        this.jdbc = jdbc;
        this.inventoryClient = inventoryClient;
        this.notificationClient = notificationClient;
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
            List<Map<String, Object>> existing = jdbc.queryForList(
                    "SELECT * FROM order_idempotency WHERE user_id = ? AND idempotency_key = ?",
                    request.userId(), normalizedKey);
            if (!existing.isEmpty()) {
                Map<String, Object> row = existing.get(0);
                if (!requestHash.equals(row.get("request_hash"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used with a different order request.");
                }
                if ("COMPLETED".equals(row.get("status")) && row.get("order_id") != null) {
                    return loadOrder((UUID) row.get("order_id"), null);
                }
                if ("IN_PROGRESS".equals(row.get("status"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "ORDER_IN_PROGRESS",
                            "Order creation with this idempotency key is already in progress.");
                }
                idempotencyRowId = (UUID) row.get("id");
                jdbc.update("UPDATE order_idempotency SET status = 'IN_PROGRESS', updated_at = NOW() WHERE id = ?",
                        idempotencyRowId);
            } else {
                idempotencyRowId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO order_idempotency (id, user_id, idempotency_key, request_hash, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'IN_PROGRESS', NOW(), NOW())
                        """, idempotencyRowId, request.userId(), normalizedKey, requestHash);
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
        for (ItemRequest item : request.items()) {
            if (item.productId() == null || item.quantity() == null || item.quantity() < 1
                    || item.unitPrice() == null || item.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid order item.");
            }
            BigDecimal lineTotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            computedSubtotal = computedSubtotal.add(lineTotal);
            rows.add(new OrderItemRow(UUID.randomUUID(), item.productId(), item.sku(), item.name(),
                    item.imageUrl(), item.productType(), item.unitPrice(), item.quantity(), lineTotal,
                    blankToNull(item.hsnSac()), item.gstRate()));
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

        jdbc.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, shipping_fee, total, currency,
                                    reservation_reference, ship_full_name, ship_phone, ship_line1, ship_line2,
                                    ship_city, ship_state, ship_pincode, discount_amount, coupon_discount_amount,
                                    tax_amount, cgst_amount, sgst_amount, igst_amount, coupon_code,
                                    fulfillment_mode, store_id, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """,
                orderId, orderNumber, request.userId(), computedSubtotal, shipping, total, currency,
                reservationReference, address.fullName(), address.phone(), address.line1(),
                blankToNull(address.line2()), address.city(), address.state(), address.pincode(),
                discountAmount, couponDiscountAmount, taxAmount, cgstAmount, sgstAmount, igstAmount,
                blankToNull(request.couponCode()), fulfillmentMode, request.storeId());
        for (OrderItemRow row : rows) {
            jdbc.update("""
                    INSERT INTO order_items (id, order_id, product_id, sku, name, image_url, product_type,
                                             unit_price, quantity, line_total, hsn_sac, gst_rate)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.id(), orderId, row.productId(), row.sku(), row.name(), row.imageUrl(),
                    row.productType(), row.unitPrice(), row.quantity(), row.lineTotal(), row.hsnSac(), row.gstRate());
        }
        insertHistory(orderId, null, "PENDING_PAYMENT", request.userId(), "BUYER", "Order placed.");
        if (idempotencyRowId != null) {
            jdbc.update("""
                    UPDATE order_idempotency SET status = 'COMPLETED', order_id = ?, updated_at = NOW()
                    WHERE id = ?
                    """, orderId, idempotencyRowId);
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
        jdbc.update("UPDATE orders SET status = 'CONFIRMED', updated_at = NOW() WHERE id = ?", orderId);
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
        jdbc.update("UPDATE orders SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?", orderId);
        insertHistory(orderId, order.status(), "CANCELLED", userId, "BUYER", "Order cancelled by customer.");
        return loadOrder(orderId, userId);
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
        jdbc.update("UPDATE orders SET status = ?, updated_at = NOW() WHERE id = ?", target, orderId);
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
        BigDecimal revenue = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total), 0) FROM orders
                WHERE status IN ('CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED')
                """, BigDecimal.class);
        BigDecimal pending = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total), 0) FROM orders WHERE status = 'PENDING_PAYMENT'
                """, BigDecimal.class);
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
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM orders o" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<OrderSummary> content = jdbc.query("""
                SELECT o.id, o.order_number, o.user_id, o.status, o.total, o.currency, o.created_at, o.updated_at,
                       (SELECT COUNT(*) FROM order_items oi WHERE oi.order_id = o.id) AS item_count
                FROM orders o
                """ + where + " ORDER BY o.created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new OrderSummary(
                        rs.getObject("id", UUID.class),
                        rs.getString("order_number"),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("status"),
                        rs.getBigDecimal("total"),
                        rs.getString("currency"),
                        rs.getInt("item_count"),
                        toInstant(rs.getTimestamp("created_at")),
                        toInstant(rs.getTimestamp("updated_at"))
                ), pageParams.toArray());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages,
                safePage == 0, totalPages == 0 || safePage >= totalPages - 1);
    }

    private OrderResponse loadOrder(UUID orderId, UUID ownerFilter) {
        List<OrderResponse> orders = jdbc.query("SELECT * FROM orders WHERE id = ?",
                (rs, rowNum) -> mapOrder(rs), orderId);
        if (orders.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        OrderResponse order = orders.get(0);
        if (ownerFilter != null && !order.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return order;
    }

    private OrderRow loadRow(UUID orderId) {
        List<OrderRow> rows = jdbc.query("""
                SELECT id, order_number, user_id, status, reservation_reference
                FROM orders WHERE id = ?
                """,
                (rs, rowNum) -> new OrderRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("order_number"),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("status"),
                        rs.getString("reservation_reference")), orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return rows.get(0);
    }

    private OrderResponse mapOrder(ResultSet rs) throws SQLException {
        UUID orderId = rs.getObject("id", UUID.class);
        List<OrderItemResponse> items = jdbc.query(
                "SELECT * FROM order_items WHERE order_id = ? ORDER BY name ASC",
                (r, n) -> new OrderItemResponse(
                        r.getObject("id", UUID.class), r.getObject("product_id", UUID.class),
                        r.getString("sku"), r.getString("name"), r.getString("image_url"),
                        r.getString("product_type"), r.getBigDecimal("unit_price"), r.getInt("quantity"),
                        r.getBigDecimal("line_total")), orderId);
        List<OrderHistoryResponse> timeline = jdbc.query(
                "SELECT * FROM order_status_history WHERE order_id = ? ORDER BY occurred_at ASC",
                (r, n) -> new OrderHistoryResponse(
                        r.getObject("id", UUID.class), r.getString("from_status"), r.getString("to_status"),
                        r.getObject("actor_id", UUID.class), r.getString("actor_role"), r.getString("note"),
                        toInstant(r.getTimestamp("occurred_at"))), orderId);
        return new OrderResponse(
                orderId,
                rs.getString("order_number"),
                rs.getObject("user_id", UUID.class),
                rs.getString("status"),
                rs.getBigDecimal("subtotal"),
                rs.getBigDecimal("shipping_fee"),
                rs.getBigDecimal("total"),
                rs.getString("currency"),
                rs.getString("reservation_reference"),
                new ShippingAddress(rs.getString("ship_full_name"), rs.getString("ship_phone"),
                        rs.getString("ship_line1"), rs.getString("ship_line2"), rs.getString("ship_city"),
                        rs.getString("ship_state"), rs.getString("ship_pincode")),
                items,
                timeline,
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")),
                rs.getBigDecimal("discount_amount"),
                rs.getBigDecimal("coupon_discount_amount"),
                rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("cgst_amount"),
                rs.getBigDecimal("sgst_amount"),
                rs.getBigDecimal("igst_amount"),
                rs.getString("coupon_code"),
                rs.getString("fulfillment_mode"),
                rs.getObject("store_id", UUID.class)
        );
    }

    private void insertHistory(UUID orderId, String from, String to, UUID actorId, String actorRole, String note) {
        jdbc.update("""
                INSERT INTO order_status_history (id, order_id, from_status, to_status, actor_id, actor_role, note, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), orderId, from, to, actorId, actorRole, note);
    }

    private void markIdempotencyFailed(UUID id) {
        if (id != null) {
            jdbc.update("UPDATE order_idempotency SET status = 'FAILED', updated_at = NOW() WHERE id = ?", id);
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
            for (ItemRequest item : request.items()) {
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
        Long value = param == null ? jdbc.queryForObject(sql, Long.class)
                : jdbc.queryForObject(sql, Long.class, param);
        return value == null ? 0 : value;
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record OrderRow(UUID id, String orderNumber, UUID userId, String status,
                            String reservationReference) {
    }

    private record OrderItemRow(UUID id, UUID productId, String sku, String name, String imageUrl,
                                String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal,
                                String hsnSac, BigDecimal gstRate) {
    }

    public record ItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                              BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal,
                              String hsnSac, BigDecimal gstRate) {
        public ItemRequest(UUID productId, String sku, String name, String imageUrl, String productType,
                           BigDecimal unitPrice, Integer quantity, BigDecimal lineTotal) {
            this(productId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null, null);
        }
    }

    public record ShippingAddress(String fullName, String phone, String line1, String line2,
                                  String city, String state, String pincode) {
    }

    public record CreateOrderRequest(UUID userId, String reservationReference, List<ItemRequest> items,
                                     BigDecimal subtotal, BigDecimal shippingFee, BigDecimal total,
                                     String currency, ShippingAddress shippingAddress,
                                     BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                                     BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                                     BigDecimal igstAmount, String couponCode, String fulfillmentMode,
                                     UUID storeId) {
        public CreateOrderRequest(UUID userId, String reservationReference, List<ItemRequest> items,
                                  BigDecimal subtotal, BigDecimal shippingFee, BigDecimal total,
                                  String currency, ShippingAddress shippingAddress) {
            this(userId, reservationReference, items, subtotal, shippingFee, total, currency, shippingAddress,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, null, "DELIVERY", null);
        }
    }

    public record PaymentConfirmationRequest(UUID actorId, String paymentId, String paymentReference) {
    }

    public record UpdateStatusRequest(String targetStatus, String note) {
    }

    public record OrderSummary(UUID id, String orderNumber, UUID userId, String status, BigDecimal total,
                               String currency, int itemCount, Instant createdAt, Instant updatedAt) {
    }

    public record OrderItemResponse(UUID id, UUID productId, String sku, String name, String imageUrl,
                                    String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
    }

    public record OrderHistoryResponse(UUID id, String fromStatus, String toStatus, UUID actorId,
                                       String actorRole, String note, Instant occurredAt) {
    }

    public record OrderResponse(UUID id, String orderNumber, UUID userId, String status, BigDecimal subtotal,
                                BigDecimal shippingFee, BigDecimal total, String currency,
                                String reservationReference, ShippingAddress shippingAddress,
                                List<OrderItemResponse> items, List<OrderHistoryResponse> timeline,
                                Instant createdAt, Instant updatedAt,
                                BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                                BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                                BigDecimal igstAmount, String couponCode, String fulfillmentMode, UUID storeId) {
        public OrderResponse(UUID id, String orderNumber, UUID userId, String status, BigDecimal subtotal,
                             BigDecimal shippingFee, BigDecimal total, String currency,
                             String reservationReference, ShippingAddress shippingAddress,
                             List<OrderItemResponse> items, List<OrderHistoryResponse> timeline,
                             Instant createdAt, Instant updatedAt) {
            this(id, orderNumber, userId, status, subtotal, shippingFee, total, currency,
                    reservationReference, shippingAddress, items, timeline, createdAt, updatedAt,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, null, "DELIVERY", null);
        }
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                                  int totalPages, boolean first, boolean last) {
    }
}
