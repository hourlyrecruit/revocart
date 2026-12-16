package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.client.InventoryInternalClient;
import com.revocart.orderfulfillment.client.NotificationInternalClient;
import com.revocart.orderfulfillment.client.PaymentInternalClient;
import com.revocart.orderfulfillment.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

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
public class FulfillmentService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> SHIPMENT_TYPES = Set.of("DELIVERY", "PICKUP");
    private static final Set<String> SHIPMENT_STATUSES = Set.of("PENDING", "READY_FOR_PICKUP", "PICKED_UP",
            "DISPATCHED", "IN_TRANSIT", "DELIVERED", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final InventoryInternalClient inventoryClient;
    private final PaymentInternalClient paymentClient;
    private final NotificationInternalClient notificationClient;

    public FulfillmentService(JdbcTemplate jdbc, InventoryInternalClient inventoryClient,
                              PaymentInternalClient paymentClient, NotificationInternalClient notificationClient) {
        this.jdbc = jdbc;
        this.inventoryClient = inventoryClient;
        this.paymentClient = paymentClient;
        this.notificationClient = notificationClient;
    }

    public ShipmentResponse createShipment(UUID actorId, UUID orderId, CreateShipmentRequest request) {
        OrderRow order = loadOrder(orderId);
        if (!Set.of("CONFIRMED", "PACKED").contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
                    "Shipment cannot be created for an order in status " + order.status() + ".");
        }
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one shipment item is required.");
        }
        String type = request.fulfillmentType() == null || request.fulfillmentType().isBlank()
                ? order.fulfillmentMode() : request.fulfillmentType().trim().toUpperCase(Locale.ROOT);
        if (!SHIPMENT_TYPES.contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Fulfillment type must be DELIVERY or PICKUP.");
        }
        if ("PICKUP".equals(type) && request.storeId() == null && order.storeId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Store is required for pickup fulfillment.");
        }
        BigDecimal shippingFee = request.shippingFee() == null ? BigDecimal.ZERO
                : request.shippingFee().setScale(2, RoundingMode.HALF_UP);
        BigDecimal subsidy = request.subsidyAmount() == null ? BigDecimal.ZERO
                : request.subsidyAmount().setScale(2, RoundingMode.HALF_UP);
        if (shippingFee.compareTo(BigDecimal.ZERO) < 0 || subsidy.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Shipping fee and subsidy cannot be negative.");
        }
        if (shippingFee.compareTo(order.shippingFee()) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SHIPPING_CHARGE_CONFLICT",
                    "Shipment shipping fee cannot exceed the order shipping fee.");
        }
        UUID shipmentId = UUID.randomUUID();
        String reference = reference("RC-SHP");
        jdbc.update("""
                INSERT INTO order_shipments (id, shipment_reference, order_id, store_id, fulfillment_type, status,
                    courier_provider, tracking_number, shipping_fee, subsidy_amount, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, NOW(), NOW())
                """, shipmentId, reference, orderId, request.storeId() == null ? order.storeId() : request.storeId(),
                type, blankToNull(request.courierProvider()), blankToNull(request.trackingNumber()),
                shippingFee, subsidy);
        for (ItemRequest item : request.items()) {
            if (item.orderItemId() == null || item.quantity() == null || item.quantity() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid shipment item.");
            }
            ItemRow orderItem = loadOrderItem(orderId, item.orderItemId());
            Integer alreadyShipped = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                    JOIN order_shipments s ON s.id = si.shipment_id
                    WHERE s.order_id = ? AND si.order_item_id = ? AND s.status <> 'CANCELLED'
                    """, Integer.class, orderId, item.orderItemId());
            Integer cancelled = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                    JOIN order_cancellations c ON c.id = ci.cancellation_id
                    WHERE c.order_id = ? AND ci.order_item_id = ?
                    """, Integer.class, orderId, item.orderItemId());
            int remaining = orderItem.quantity() - (alreadyShipped == null ? 0 : alreadyShipped)
                    - (cancelled == null ? 0 : cancelled);
            if (item.quantity() > remaining) {
                throw new ApiException(HttpStatus.CONFLICT, "SHIPMENT_QUANTITY_EXCEEDED",
                        "Shipment quantity exceeds the remaining unshipped quantity.");
            }
            jdbc.update("""
                    INSERT INTO order_shipment_items (id, shipment_id, order_item_id, product_id, quantity)
                    VALUES (?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), shipmentId, item.orderItemId(), orderItem.productId(), item.quantity());
        }
        if ("CONFIRMED".equals(order.status())) {
            jdbc.update("UPDATE orders SET status = 'PACKED', updated_at = NOW() WHERE id = ?", orderId);
            history(orderId, order.status(), "PACKED", actorId, "ADMIN", "Shipment " + reference + " created.");
        }
        return getShipment(shipmentId);
    }

    public ShipmentResponse updateShipment(UUID actorId, UUID shipmentId, UpdateShipmentRequest request) {
        ShipmentRow shipment = loadShipment(shipmentId);
        if (request == null || request.status() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Shipment status is required.");
        }
        String target = request.status().trim().toUpperCase(Locale.ROOT);
        if (!SHIPMENT_STATUSES.contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SHIPMENT_STATUS", "Unsupported shipment status.");
        }
        if (target.equals(shipment.status())) {
            return getShipment(shipmentId);
        }
        boolean valid = switch (shipment.status()) {
            case "PENDING" -> Set.of("READY_FOR_PICKUP", "DISPATCHED", "CANCELLED").contains(target);
            case "READY_FOR_PICKUP" -> Set.of("PICKED_UP", "CANCELLED").contains(target);
            case "PICKED_UP" -> target.equals("DELIVERED");
            case "DISPATCHED" -> Set.of("IN_TRANSIT", "DELIVERED").contains(target);
            case "IN_TRANSIT" -> target.equals("DELIVERED");
            default -> false;
        };
        if (!valid) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_SHIPMENT_TRANSITION",
                    "Cannot move shipment from " + shipment.status() + " to " + target + ".");
        }
        if (Set.of("DISPATCHED", "IN_TRANSIT").contains(target)
                && (blankToNull(request.courierProvider()) == null && blankToNull(shipment.courierProvider()) == null
                || blankToNull(request.trackingNumber()) == null && blankToNull(shipment.trackingNumber()) == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Courier provider and tracking number are required before dispatch.");
        }
        jdbc.update("""
                UPDATE order_shipments
                SET status = ?, courier_provider = COALESCE(?, courier_provider),
                    tracking_number = COALESCE(?, tracking_number), tracking_url = COALESCE(?, tracking_url),
                    manual_tracking_note = COALESCE(?, manual_tracking_note),
                    shipped_at = CASE WHEN ? IN ('DISPATCHED', 'IN_TRANSIT') THEN COALESCE(shipped_at, NOW()) ELSE shipped_at END,
                    delivered_at = CASE WHEN ? = 'DELIVERED' THEN COALESCE(delivered_at, NOW()) ELSE delivered_at END,
                    updated_at = NOW()
                WHERE id = ?
                """, target, blankToNull(request.courierProvider()), blankToNull(request.trackingNumber()),
                blankToNull(request.trackingUrl()), blankToNull(request.manualTrackingNote()), target, target,
                shipmentId);
        if ("DELIVERED".equals(target)) {
            history(shipment.orderId(), null, null, actorId, "ADMIN",
                    "Shipment " + shipment.shipmentReference() + " delivered.");
            notificationClient.notifyUser(shipment.userId(), "ORDER_DELIVERED", "Order delivered",
                    "Your order " + shipment.orderNumber() + " has been delivered.", "ORDER", shipment.orderId());
            markOrderDeliveredIfComplete(shipment.orderId());
        } else {
            history(shipment.orderId(), null, null, actorId, "ADMIN",
                    "Shipment " + shipment.shipmentReference() + " status changed to " + target + ".");
        }
        if ("PICKED_UP".equals(target)) {
            notificationClient.notifyUser(shipment.userId(), "ORDER_PICKED_UP", "Order picked up",
                    "Your order " + shipment.orderNumber() + " was picked up from the store.", "ORDER", shipment.orderId());
        }
        return getShipment(shipmentId);
    }

    public List<ShipmentResponse> listOwnShipments(UUID userId, UUID orderId) {
        OrderRow order = loadOrder(orderId);
        if (!order.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return listShipments(orderId);
    }

    public List<ShipmentResponse> listAdminShipments(UUID orderId) {
        loadOrder(orderId);
        return listShipments(orderId);
    }

    public CancellationResponse cancelItems(UUID actorId, String actorRole, UUID ownerFilter, UUID orderId,
                                            CancelItemsRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()
                || request.reason() == null || request.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Reason and at least one cancellation item are required.");
        }
        OrderRow order = loadOrder(orderId);
        if (ownerFilter != null && !order.userId().equals(ownerFilter)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        if (!Set.of("CONFIRMED", "PACKED").contains(order.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_NOT_ALLOWED",
                    "Partial cancellation is allowed only before dispatch.");
        }
        Long dispatched = jdbc.queryForObject("""
                SELECT COUNT(*) FROM order_shipments
                WHERE order_id = ? AND status IN ('DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'PICKED_UP')
                """, Long.class, orderId);
        if (dispatched != null && dispatched > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_NOT_ALLOWED",
                    "Order items cannot be cancelled after dispatch.");
        }
        BigDecimal cancelSubtotal = BigDecimal.ZERO;
        int totalCancelledQty = 0;
        List<CancelLine> lines = new ArrayList<>();
        for (ItemRequest requested : request.items()) {
            if (requested.orderItemId() == null || requested.quantity() == null || requested.quantity() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid cancellation item.");
            }
            ItemRow item = loadOrderItem(orderId, requested.orderItemId());
            Integer previouslyCancelled = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                    JOIN order_cancellations c ON c.id = ci.cancellation_id
                    WHERE c.order_id = ? AND ci.order_item_id = ?
                    """, Integer.class, orderId, requested.orderItemId());
            Integer alreadyShipped = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                    JOIN order_shipments s ON s.id = si.shipment_id
                    WHERE s.order_id = ? AND si.order_item_id = ? AND s.status <> 'CANCELLED'
                    """, Integer.class, orderId, requested.orderItemId());
            int cancellable = item.quantity() - (previouslyCancelled == null ? 0 : previouslyCancelled)
                    - (alreadyShipped == null ? 0 : alreadyShipped);
            if (requested.quantity() > cancellable) {
                throw new ApiException(HttpStatus.CONFLICT, "CANCEL_QUANTITY_EXCEEDED",
                        "Cancellation quantity exceeds the remaining cancellable quantity.");
            }
            BigDecimal amount = item.unitPrice().multiply(BigDecimal.valueOf(requested.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            cancelSubtotal = cancelSubtotal.add(amount);
            totalCancelledQty += requested.quantity();
            lines.add(new CancelLine(item.id(), requested.quantity(), amount));
        }
        int totalOrderQty = jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id = ?", Integer.class, orderId);
        int previouslyCancelledTotal = jdbc.queryForObject("""
                SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                JOIN order_cancellations c ON c.id = ci.cancellation_id WHERE c.order_id = ?
                """, Integer.class, orderId);
        boolean fullCancellation = totalCancelledQty + previouslyCancelledTotal >= totalOrderQty;
        BigDecimal discountPortion = order.subtotal().compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : order.discountAmount().multiply(cancelSubtotal)
                .divide(order.subtotal(), 2, RoundingMode.HALF_UP);
        BigDecimal taxPortion = order.subtotal().compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : order.taxAmount().multiply(cancelSubtotal)
                .divide(order.subtotal(), 2, RoundingMode.HALF_UP);
        BigDecimal shippingPortion = fullCancellation ? order.shippingFee() : BigDecimal.ZERO;
        BigDecimal refundAmount = cancelSubtotal.subtract(discountPortion).add(taxPortion).add(shippingPortion)
                .max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        if (refundAmount.compareTo(order.total()) > 0) {
            refundAmount = order.total();
        }
        BigDecimal newSubtotal = order.subtotal().subtract(cancelSubtotal).max(BigDecimal.ZERO);
        BigDecimal newDiscount = order.discountAmount().subtract(discountPortion).max(BigDecimal.ZERO);
        BigDecimal newTax = order.taxAmount().subtract(taxPortion).max(BigDecimal.ZERO);
        BigDecimal newShipping = fullCancellation ? BigDecimal.ZERO : order.shippingFee();
        BigDecimal newTotal = order.total().subtract(refundAmount).max(BigDecimal.ZERO);
        if (fullCancellation) {
            newSubtotal = BigDecimal.ZERO;
            newDiscount = BigDecimal.ZERO;
            newTax = BigDecimal.ZERO;
            newTotal = BigDecimal.ZERO;
        }
        UUID cancellationId = UUID.randomUUID();
        String reference = reference("RC-CAN");
        String status = refundAmount.compareTo(BigDecimal.ZERO) > 0 ? "REFUND_PENDING" : "COMPLETED";
        jdbc.update("""
                INSERT INTO order_cancellations (id, cancellation_reference, order_id, cancellation_type, reason,
                    refund_amount, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, cancellationId, reference, orderId, fullCancellation ? "FULL" : "PARTIAL",
                request.reason().trim(), refundAmount, status, actorId);
        for (CancelLine line : lines) {
            jdbc.update("""
                    INSERT INTO order_cancellation_items (id, cancellation_id, order_item_id, quantity, amount)
                    VALUES (?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), cancellationId, line.orderItemId(), line.quantity(), line.amount());
        }
        String newOrderStatus = fullCancellation ? "CANCELLED" : order.status();
        jdbc.update("""
                UPDATE orders SET subtotal = ?, discount_amount = ?, tax_amount = ?, cgst_amount = ?,
                    sgst_amount = ?, igst_amount = ?, shipping_fee = ?, total = ?, status = ?, updated_at = NOW()
                WHERE id = ?
                """, newSubtotal, newDiscount, newTax,
                fullCancellation ? BigDecimal.ZERO : order.cgstAmount().max(BigDecimal.ZERO),
                fullCancellation ? BigDecimal.ZERO : order.sgstAmount().max(BigDecimal.ZERO),
                fullCancellation ? BigDecimal.ZERO : order.igstAmount().max(BigDecimal.ZERO),
                newShipping, newTotal, newOrderStatus, orderId);
        history(orderId, order.status(), newOrderStatus, actorId, actorRole,
                (fullCancellation ? "Full cancellation " : "Partial cancellation ") + reference + ": " + request.reason().trim());
        if (fullCancellation) {
            inventoryClient.releaseReservation(order.reservationReference(),
                    "Order cancelled (" + order.orderNumber() + ").");
        }
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            attemptRefund(orderId, cancellationId, actorId, refundAmount, reference);
        }
        return getCancellation(cancellationId);
    }

    public CancellationResponse retryRefund(UUID actorId, UUID cancellationId) {
        CancellationRow row = loadCancellation(cancellationId);
        if ("REFUNDED".equals(row.status()) || "COMPLETED".equals(row.status())) {
            return getCancellation(cancellationId);
        }
        attemptRefund(row.orderId(), row.id(), actorId, row.refundAmount(), row.cancellationReference());
        return getCancellation(cancellationId);
    }

    private void attemptRefund(UUID orderId, UUID cancellationId, UUID actorId, BigDecimal amount, String reference) {
        try {
            Map<String, Object> response = paymentClient.createRefund(orderId, amount,
                    "Order cancellation " + reference, "cancel:" + cancellationId, actorId);
            String refundStatus = response.get("status") == null ? "PROCESSING"
                    : String.valueOf(response.get("status")).toUpperCase(Locale.ROOT);
            String status = "COMPLETED".equals(refundStatus) ? "REFUNDED" : "REFUND_PENDING";
            jdbc.update("UPDATE order_cancellations SET status = ? WHERE id = ?", status, cancellationId);
        } catch (RuntimeException ex) {
            jdbc.update("UPDATE order_cancellations SET status = 'REFUND_PENDING' WHERE id = ?", cancellationId);
        }
    }

    public List<CancellationResponse> listCancellations(UUID orderId) {
        loadOrder(orderId);
        return jdbc.query("SELECT * FROM order_cancellations WHERE order_id = ? ORDER BY created_at DESC",
                (rs, n) -> mapCancellation(rs), orderId);
    }

    private void markOrderDeliveredIfComplete(UUID orderId) {
        Integer ordered = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id = ?",
                Integer.class, orderId);
        Integer cancelled = jdbc.queryForObject("""
                SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                JOIN order_cancellations c ON c.id = ci.cancellation_id WHERE c.order_id = ?
                """, Integer.class, orderId);
        Integer delivered = jdbc.queryForObject("""
                SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                JOIN order_shipments s ON s.id = si.shipment_id
                WHERE s.order_id = ? AND s.status = 'DELIVERED'
                """, Integer.class, orderId);
        int target = (ordered == null ? 0 : ordered) - (cancelled == null ? 0 : cancelled);
        if (target > 0 && delivered != null && delivered >= target) {
            OrderRow order = loadOrder(orderId);
            if (!Set.of("DELIVERED", "CANCELLED").contains(order.status())) {
                jdbc.update("UPDATE orders SET status = 'DELIVERED', updated_at = NOW() WHERE id = ?", orderId);
                history(orderId, order.status(), "DELIVERED", null, "SYSTEM", "All shipments delivered.");
            }
        }
    }

    private List<ShipmentResponse> listShipments(UUID orderId) {
        List<ShipmentRow> rows = jdbc.query("SELECT * FROM order_shipments WHERE order_id = ? ORDER BY created_at",
                (rs, n) -> mapShipmentRow(rs), orderId);
        List<ShipmentResponse> result = new ArrayList<>();
        for (ShipmentRow row : rows) {
            result.add(toShipmentResponse(row));
        }
        return result;
    }

    private ShipmentResponse getShipment(UUID shipmentId) {
        return toShipmentResponse(loadShipment(shipmentId));
    }

    private ShipmentResponse toShipmentResponse(ShipmentRow row) {
        List<Map<String, Object>> items = jdbc.query("""
                SELECT si.order_item_id, si.product_id, si.quantity FROM order_shipment_items si
                WHERE si.shipment_id = ?
                """, (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderItemId", rs.getObject("order_item_id", UUID.class));
            m.put("productId", rs.getObject("product_id", UUID.class));
            m.put("quantity", rs.getInt("quantity"));
            return m;
        }, row.id());
        return new ShipmentResponse(row.id(), row.shipmentReference(), row.orderId(), row.storeId(),
                row.fulfillmentType(), row.status(), row.courierProvider(), row.trackingNumber(),
                row.shippingFee(), row.subsidyAmount(), row.trackingUrl(), row.manualTrackingNote(),
                row.shippedAt(), row.deliveredAt(), row.createdAt(), row.updatedAt(), items);
    }

    private ShipmentRow loadShipment(UUID shipmentId) {
        List<ShipmentRow> rows = jdbc.query("""
                SELECT s.*, o.user_id, o.order_number FROM order_shipments s
                JOIN orders o ON o.id = s.order_id WHERE s.id = ?
                """, (rs, n) -> mapShipmentRow(rs), shipmentId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Shipment was not found.");
        }
        return rows.get(0);
    }

    private OrderRow loadOrder(UUID orderId) {
        List<OrderRow> rows = jdbc.query("SELECT * FROM orders WHERE id = ?",
                (rs, n) -> new OrderRow(rs.getObject("id", UUID.class), rs.getString("order_number"),
                        rs.getObject("user_id", UUID.class), rs.getString("status"),
                        rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount_amount"),
                        rs.getBigDecimal("tax_amount"), rs.getBigDecimal("cgst_amount"),
                        rs.getBigDecimal("sgst_amount"), rs.getBigDecimal("igst_amount"),
                        rs.getBigDecimal("shipping_fee"), rs.getBigDecimal("total"),
                        rs.getString("reservation_reference"), rs.getString("fulfillment_mode"),
                        rs.getObject("store_id", UUID.class)), orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return rows.get(0);
    }

    private ItemRow loadOrderItem(UUID orderId, UUID itemId) {
        List<ItemRow> rows = jdbc.query("""
                SELECT id, product_id, sku, name, unit_price, quantity, line_total, hsn_sac, gst_rate
                FROM order_items WHERE id = ? AND order_id = ?
                """, (rs, n) -> new ItemRow(rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getString("sku"), rs.getString("name"),
                rs.getBigDecimal("unit_price"), rs.getInt("quantity"), rs.getBigDecimal("line_total"),
                rs.getString("hsn_sac"), rs.getBigDecimal("gst_rate")), itemId, orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_ITEM_NOT_FOUND",
                    "Order item was not found in this order.");
        }
        return rows.get(0);
    }

    private CancellationResponse getCancellation(UUID id) {
        List<CancellationResponse> rows = jdbc.query("SELECT * FROM order_cancellations WHERE id = ?",
                (rs, n) -> mapCancellation(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CANCELLATION_NOT_FOUND", "Cancellation was not found.");
        }
        return rows.get(0);
    }

    private CancellationRow loadCancellation(UUID id) {
        List<CancellationRow> rows = jdbc.query("SELECT * FROM order_cancellations WHERE id = ?",
                (rs, n) -> new CancellationRow(rs.getObject("id", UUID.class),
                        rs.getString("cancellation_reference"), rs.getObject("order_id", UUID.class),
                        rs.getString("cancellation_type"), rs.getString("reason"),
                        rs.getBigDecimal("refund_amount"), rs.getString("status"),
                        rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at"))), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CANCELLATION_NOT_FOUND", "Cancellation was not found.");
        }
        return rows.get(0);
    }

    private CancellationResponse mapCancellation(ResultSet rs) throws SQLException {
        UUID id = rs.getObject("id", UUID.class);
        List<Map<String, Object>> items = jdbc.query("""
                SELECT order_item_id, quantity, amount FROM order_cancellation_items WHERE cancellation_id = ?
                """, (r, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderItemId", r.getObject("order_item_id", UUID.class));
            m.put("quantity", r.getInt("quantity"));
            m.put("amount", r.getBigDecimal("amount"));
            return m;
        }, id);
        return new CancellationResponse(id, rs.getString("cancellation_reference"),
                rs.getObject("order_id", UUID.class), rs.getString("cancellation_type"),
                rs.getString("reason"), rs.getBigDecimal("refund_amount"), rs.getString("status"),
                rs.getObject("created_by", UUID.class), toInstant(rs.getTimestamp("created_at")), items);
    }

    private ShipmentRow mapShipmentRow(ResultSet rs) throws SQLException {
        UUID orderId = rs.getObject("order_id", UUID.class);
        List<UUID> userIds = jdbc.query("SELECT user_id FROM orders WHERE id = ?",
                (r, n) -> r.getObject("user_id", UUID.class), orderId);
        List<String> orderNumbers = jdbc.query("SELECT order_number FROM orders WHERE id = ?",
                (r, n) -> r.getString("order_number"), orderId);
        return new ShipmentRow(rs.getObject("id", UUID.class), rs.getString("shipment_reference"), orderId,
                userIds.isEmpty() ? null : userIds.get(0), orderNumbers.isEmpty() ? null : orderNumbers.get(0),
                rs.getObject("store_id", UUID.class), rs.getString("fulfillment_type"), rs.getString("status"),
                rs.getString("courier_provider"), rs.getString("tracking_number"), rs.getBigDecimal("shipping_fee"),
                rs.getBigDecimal("subsidy_amount"), rs.getString("tracking_url"),
                rs.getString("manual_tracking_note"), toInstant(rs.getTimestamp("shipped_at")),
                toInstant(rs.getTimestamp("delivered_at")), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private void history(UUID orderId, String from, String to, UUID actorId, String role, String note) {
        jdbc.update("""
                INSERT INTO order_status_history (id, order_id, from_status, to_status, actor_id, actor_role, note, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """, UUID.randomUUID(), orderId, from, to, actorId, role, note);
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record OrderRow(UUID id, String orderNumber, UUID userId, String status, BigDecimal subtotal,
                            BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal cgstAmount,
                            BigDecimal sgstAmount, BigDecimal igstAmount, BigDecimal shippingFee, BigDecimal total,
                            String reservationReference, String fulfillmentMode, UUID storeId) {
    }

    private record ItemRow(UUID id, UUID productId, String sku, String name, BigDecimal unitPrice, int quantity,
                           BigDecimal lineTotal, String hsnSac, BigDecimal gstRate) {
    }

    private record CancelLine(UUID orderItemId, int quantity, BigDecimal amount) {
    }

    private record ShipmentRow(UUID id, String shipmentReference, UUID orderId, UUID userId, String orderNumber,
                               UUID storeId, String fulfillmentType, String status, String courierProvider,
                               String trackingNumber, BigDecimal shippingFee, BigDecimal subsidyAmount,
                               String trackingUrl, String manualTrackingNote, Instant shippedAt,
                               Instant deliveredAt, Instant createdAt, Instant updatedAt) {
    }

    private record CancellationRow(UUID id, String cancellationReference, UUID orderId, String cancellationType,
                                   String reason, BigDecimal refundAmount, String status, UUID createdBy,
                                   Instant createdAt) {
    }

    public record ItemRequest(UUID orderItemId, Integer quantity) {
    }

    public record CreateShipmentRequest(UUID storeId, String fulfillmentType, String courierProvider,
                                        String trackingNumber, BigDecimal shippingFee, BigDecimal subsidyAmount,
                                        List<ItemRequest> items) {
    }

    public record UpdateShipmentRequest(String status, String courierProvider, String trackingNumber,
                                        String trackingUrl, String manualTrackingNote) {
    }

    public record CancelItemsRequest(String reason, List<ItemRequest> items) {
    }

    public record ShipmentResponse(UUID id, String shipmentReference, UUID orderId, UUID storeId,
                                   String fulfillmentType, String status, String courierProvider,
                                   String trackingNumber, BigDecimal shippingFee, BigDecimal subsidyAmount,
                                   String trackingUrl, String manualTrackingNote, Instant shippedAt,
                                   Instant deliveredAt, Instant createdAt, Instant updatedAt,
                                   List<Map<String, Object>> items) {
    }

    public record CancellationResponse(UUID id, String cancellationReference, UUID orderId,
                                       String cancellationType, String reason, BigDecimal refundAmount,
                                       String status, UUID createdBy, Instant createdAt,
                                       List<Map<String, Object>> items) {
    }
}
