package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.dto.request.CancelItemsRequest;
import com.revocart.orderfulfillment.dto.request.CreateShipmentRequest;
import com.revocart.orderfulfillment.dto.request.FulfillmentItemRequest;
import com.revocart.orderfulfillment.dto.request.UpdateShipmentRequest;
import com.revocart.orderfulfillment.dto.response.CancellationResponse;
import com.revocart.orderfulfillment.dto.response.ShipmentResponse;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
@Transactional
public class FulfillmentRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> SHIPMENT_TYPES = Set.of("DELIVERY", "PICKUP");
    private static final Set<String> SHIPMENT_STATUSES = Set.of("PENDING", "READY_FOR_PICKUP", "PICKED_UP",
            "DISPATCHED", "IN_TRANSIT", "DELIVERED", "CANCELLED");

    private final EntityManager em;
    private final InventoryInternalClient inventoryClient;
    private final PaymentInternalClient paymentClient;
    private final NotificationInternalClient notificationClient;

    public FulfillmentRepository(EntityManager em, InventoryInternalClient inventoryClient,
                              PaymentInternalClient paymentClient, NotificationInternalClient notificationClient) {
        this.em = em;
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
        em.createNativeQuery("""
                INSERT INTO order_shipments (id, shipment_reference, order_id, store_id, fulfillment_type, status,
                    courier_provider, tracking_number, shipping_fee, subsidy_amount, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, shipmentId).setParameter(2, reference).setParameter(3, orderId)
                .setParameter(4, request.storeId() == null ? order.storeId() : request.storeId())
                .setParameter(5, type).setParameter(6, blankToNull(request.courierProvider()))
                .setParameter(7, blankToNull(request.trackingNumber())).setParameter(8, shippingFee)
                .setParameter(9, subsidy).executeUpdate();
        for (FulfillmentItemRequest item : request.items()) {
            if (item.orderItemId() == null || item.quantity() == null || item.quantity() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid shipment item.");
            }
            ItemRow orderItem = loadOrderItem(orderId, item.orderItemId());
            Integer alreadyShipped = singleInt("""
                    SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                    JOIN order_shipments s ON s.id = si.shipment_id
                    WHERE s.order_id = ? AND si.order_item_id = ? AND s.status <> 'CANCELLED'
                    """, orderId, item.orderItemId());
            Integer cancelled = singleInt("""
                    SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                    JOIN order_cancellations c ON c.id = ci.cancellation_id
                    WHERE c.order_id = ? AND ci.order_item_id = ?
                    """, orderId, item.orderItemId());
            int remaining = orderItem.quantity() - (alreadyShipped == null ? 0 : alreadyShipped)
                    - (cancelled == null ? 0 : cancelled);
            if (item.quantity() > remaining) {
                throw new ApiException(HttpStatus.CONFLICT, "SHIPMENT_QUANTITY_EXCEEDED",
                        "Shipment quantity exceeds the remaining unshipped quantity.");
            }
            em.createNativeQuery("""
                    INSERT INTO order_shipment_items (id, shipment_id, order_item_id, product_id, quantity)
                    VALUES (?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, shipmentId)
                    .setParameter(3, item.orderItemId()).setParameter(4, orderItem.productId())
                    .setParameter(5, item.quantity()).executeUpdate();
        }
        if ("CONFIRMED".equals(order.status())) {
            em.createNativeQuery("UPDATE orders SET status = 'PACKED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, orderId).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE order_shipments
                SET status = ?, courier_provider = COALESCE(?, courier_provider),
                    tracking_number = COALESCE(?, tracking_number), tracking_url = COALESCE(?, tracking_url),
                    manual_tracking_note = COALESCE(?, manual_tracking_note),
                    shipped_at = CASE WHEN ? IN ('DISPATCHED', 'IN_TRANSIT') THEN COALESCE(shipped_at, NOW()) ELSE shipped_at END,
                    delivered_at = CASE WHEN ? = 'DELIVERED' THEN COALESCE(delivered_at, NOW()) ELSE delivered_at END,
                    updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, target).setParameter(2, blankToNull(request.courierProvider()))
                .setParameter(3, blankToNull(request.trackingNumber())).setParameter(4, blankToNull(request.trackingUrl()))
                .setParameter(5, blankToNull(request.manualTrackingNote())).setParameter(6, target)
                .setParameter(7, target).setParameter(8, shipmentId).executeUpdate();
        String orderStatus = loadOrder(shipment.orderId()).status();
        if ("DELIVERED".equals(target)) {
            history(shipment.orderId(), orderStatus, orderStatus, actorId, "ADMIN",
                    "Shipment " + shipment.shipmentReference() + " delivered.");
            notificationClient.notifyUser(shipment.userId(), "ORDER_DELIVERED", "Order delivered",
                    "Your order " + shipment.orderNumber() + " has been delivered.", "ORDER", shipment.orderId());
            markOrderDeliveredIfComplete(shipment.orderId());
        } else {
            history(shipment.orderId(), orderStatus, orderStatus, actorId, "ADMIN",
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
        Long dispatched = singleLong("""
                SELECT COUNT(*) FROM order_shipments
                WHERE order_id = ? AND status IN ('DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'PICKED_UP')
                """, orderId);
        if (dispatched != null && dispatched > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_NOT_ALLOWED",
                    "Order items cannot be cancelled after dispatch.");
        }
        BigDecimal cancelSubtotal = BigDecimal.ZERO;
        int totalCancelledQty = 0;
        List<CancelLine> lines = new ArrayList<>();
        for (FulfillmentItemRequest requested : request.items()) {
            if (requested.orderItemId() == null || requested.quantity() == null || requested.quantity() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid cancellation item.");
            }
            ItemRow item = loadOrderItem(orderId, requested.orderItemId());
            Integer previouslyCancelled = singleInt("""
                    SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                    JOIN order_cancellations c ON c.id = ci.cancellation_id
                    WHERE c.order_id = ? AND ci.order_item_id = ?
                    """, orderId, requested.orderItemId());
            Integer alreadyShipped = singleInt("""
                    SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                    JOIN order_shipments s ON s.id = si.shipment_id
                    WHERE s.order_id = ? AND si.order_item_id = ? AND s.status <> 'CANCELLED'
                    """, orderId, requested.orderItemId());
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
        int totalOrderQty = singleInt("SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id = ?", orderId);
        int previouslyCancelledTotal = singleInt("""
                SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                JOIN order_cancellations c ON c.id = ci.cancellation_id WHERE c.order_id = ?
                """, orderId);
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
        em.createNativeQuery("""
                INSERT INTO order_cancellations (id, cancellation_reference, order_id, cancellation_type, reason,
                    refund_amount, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, cancellationId).setParameter(2, reference).setParameter(3, orderId)
                .setParameter(4, fullCancellation ? "FULL" : "PARTIAL").setParameter(5, request.reason().trim())
                .setParameter(6, refundAmount).setParameter(7, status).setParameter(8, actorId).executeUpdate();
        for (CancelLine line : lines) {
            em.createNativeQuery("""
                    INSERT INTO order_cancellation_items (id, cancellation_id, order_item_id, quantity, amount)
                    VALUES (?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, cancellationId)
                    .setParameter(3, line.orderItemId()).setParameter(4, line.quantity())
                    .setParameter(5, line.amount()).executeUpdate();
        }
        String newOrderStatus = fullCancellation ? "CANCELLED" : order.status();
        em.createNativeQuery("""
                UPDATE orders SET subtotal = ?, discount_amount = ?, tax_amount = ?, cgst_amount = ?,
                    sgst_amount = ?, igst_amount = ?, shipping_fee = ?, total = ?, status = ?, updated_at = NOW()
                WHERE id = ?
                """)
                .setParameter(1, newSubtotal).setParameter(2, newDiscount).setParameter(3, newTax)
                .setParameter(4, fullCancellation ? BigDecimal.ZERO : order.cgstAmount().max(BigDecimal.ZERO))
                .setParameter(5, fullCancellation ? BigDecimal.ZERO : order.sgstAmount().max(BigDecimal.ZERO))
                .setParameter(6, fullCancellation ? BigDecimal.ZERO : order.igstAmount().max(BigDecimal.ZERO))
                .setParameter(7, newShipping).setParameter(8, newTotal).setParameter(9, newOrderStatus)
                .setParameter(10, orderId).executeUpdate();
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
            em.createNativeQuery("UPDATE order_cancellations SET status = ? WHERE id = ?")
                    .setParameter(1, status).setParameter(2, cancellationId).executeUpdate();
        } catch (RuntimeException ex) {
            em.createNativeQuery("UPDATE order_cancellations SET status = 'REFUND_PENDING' WHERE id = ?")
                    .setParameter(1, cancellationId).executeUpdate();
        }
    }

    public List<CancellationResponse> listCancellations(UUID orderId) {
        loadOrder(orderId);
        List<Tuple> rows = queryTuples("SELECT * FROM order_cancellations WHERE order_id = ? ORDER BY created_at DESC", orderId);
        List<CancellationResponse> out = new ArrayList<>();
        for (Tuple t : rows) out.add(mapCancellation(t));
        return out;
    }

    private void markOrderDeliveredIfComplete(UUID orderId) {
        int ordered = singleInt("SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id = ?", orderId);
        int cancelled = singleInt("""
                SELECT COALESCE(SUM(ci.quantity), 0) FROM order_cancellation_items ci
                JOIN order_cancellations c ON c.id = ci.cancellation_id WHERE c.order_id = ?
                """, orderId);
        int delivered = singleInt("""
                SELECT COALESCE(SUM(si.quantity), 0) FROM order_shipment_items si
                JOIN order_shipments s ON s.id = si.shipment_id
                WHERE s.order_id = ? AND s.status = 'DELIVERED'
                """, orderId);
        int target = ordered - cancelled;
        if (target > 0 && delivered >= target) {
            OrderRow order = loadOrder(orderId);
            if (!Set.of("DELIVERED", "CANCELLED").contains(order.status())) {
                em.createNativeQuery("UPDATE orders SET status = 'DELIVERED', updated_at = NOW() WHERE id = ?")
                        .setParameter(1, orderId).executeUpdate();
                history(orderId, order.status(), "DELIVERED", null, "SYSTEM", "All shipments delivered.");
            }
        }
    }

    private List<ShipmentResponse> listShipments(UUID orderId) {
        List<Tuple> rows = queryTuples("SELECT * FROM order_shipments WHERE order_id = ? ORDER BY created_at", orderId);
        List<ShipmentResponse> result = new ArrayList<>();
        for (Tuple t : rows) {
            ShipmentRow row = mapShipmentRow(t);
            result.add(toShipmentResponse(row));
        }
        return result;
    }

    private ShipmentResponse getShipment(UUID shipmentId) {
        return toShipmentResponse(loadShipment(shipmentId));
    }

    private ShipmentResponse toShipmentResponse(ShipmentRow row) {
        List<Tuple> itemRows = queryTuples("""
                SELECT si.order_item_id, si.product_id, si.quantity FROM order_shipment_items si
                WHERE si.shipment_id = ?
                """, row.id());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Tuple t : itemRows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderItemId", t.get("order_item_id", UUID.class));
            m.put("productId", t.get("product_id", UUID.class));
            m.put("quantity", ((Number) t.get("quantity")).intValue());
            items.add(m);
        }
        return new ShipmentResponse(row.id(), row.shipmentReference(), row.orderId(), row.storeId(),
                row.fulfillmentType(), row.status(), row.courierProvider(), row.trackingNumber(),
                row.shippingFee(), row.subsidyAmount(), row.trackingUrl(), row.manualTrackingNote(),
                row.shippedAt(), row.deliveredAt(), row.createdAt(), row.updatedAt(), items);
    }

    private ShipmentRow loadShipment(UUID shipmentId) {
        List<Tuple> rows = queryTuples("""
                SELECT s.*, o.user_id, o.order_number FROM order_shipments s
                JOIN orders o ON o.id = s.order_id WHERE s.id = ?
                """, shipmentId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Shipment was not found.");
        }
        return mapShipmentRow(rows.get(0));
    }

    private OrderRow loadOrder(UUID orderId) {
        List<Tuple> rows = queryTuples("SELECT * FROM orders WHERE id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        Tuple t = rows.get(0);
        return new OrderRow(t.get("id", UUID.class), t.get("order_number", String.class),
                t.get("user_id", UUID.class), t.get("status", String.class),
                t.get("subtotal", BigDecimal.class), t.get("discount_amount", BigDecimal.class),
                t.get("tax_amount", BigDecimal.class), t.get("cgst_amount", BigDecimal.class),
                t.get("sgst_amount", BigDecimal.class), t.get("igst_amount", BigDecimal.class),
                t.get("shipping_fee", BigDecimal.class), t.get("total", BigDecimal.class),
                t.get("reservation_reference", String.class), t.get("fulfillment_mode", String.class),
                t.get("store_id", UUID.class));
    }

    private ItemRow loadOrderItem(UUID orderId, UUID itemId) {
        List<Tuple> rows = queryTuples("""
                SELECT id, product_id, sku, name, unit_price, quantity, line_total, hsn_sac, gst_rate
                FROM order_items WHERE id = ? AND order_id = ?
                """, itemId, orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_ITEM_NOT_FOUND",
                    "Order item was not found in this order.");
        }
        Tuple t = rows.get(0);
        return new ItemRow(t.get("id", UUID.class), t.get("product_id", UUID.class),
                t.get("sku", String.class), t.get("name", String.class),
                t.get("unit_price", BigDecimal.class), ((Number) t.get("quantity")).intValue(),
                t.get("line_total", BigDecimal.class), t.get("hsn_sac", String.class),
                t.get("gst_rate", BigDecimal.class));
    }

    private CancellationResponse getCancellation(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM order_cancellations WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CANCELLATION_NOT_FOUND", "Cancellation was not found.");
        }
        return mapCancellation(rows.get(0));
    }

    private CancellationRow loadCancellation(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM order_cancellations WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CANCELLATION_NOT_FOUND", "Cancellation was not found.");
        }
        Tuple t = rows.get(0);
        return new CancellationRow(t.get("id", UUID.class), t.get("cancellation_reference", String.class),
                t.get("order_id", UUID.class), t.get("cancellation_type", String.class),
                t.get("reason", String.class), t.get("refund_amount", BigDecimal.class),
                t.get("status", String.class), t.get("created_by", UUID.class),
                toInstant(t.get("created_at")));
    }

    private CancellationResponse mapCancellation(Tuple t) {
        UUID id = t.get("id", UUID.class);
        List<Tuple> itemRows = queryTuples("""
                SELECT order_item_id, quantity, amount FROM order_cancellation_items WHERE cancellation_id = ?
                """, id);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Tuple ir : itemRows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderItemId", ir.get("order_item_id", UUID.class));
            m.put("quantity", ((Number) ir.get("quantity")).intValue());
            m.put("amount", ir.get("amount", BigDecimal.class));
            items.add(m);
        }
        return new CancellationResponse(id, t.get("cancellation_reference", String.class),
                t.get("order_id", UUID.class), t.get("cancellation_type", String.class),
                t.get("reason", String.class), t.get("refund_amount", BigDecimal.class),
                t.get("status", String.class), t.get("created_by", UUID.class),
                toInstant(t.get("created_at")), items);
    }

    private ShipmentRow mapShipmentRow(Tuple t) {
        UUID orderId = t.get("order_id", UUID.class);
        List<Tuple> userRows = queryTuples("SELECT user_id, order_number FROM orders WHERE id = ?", orderId);
        UUID userId = userRows.isEmpty() ? null : userRows.get(0).get("user_id", UUID.class);
        String orderNumber = userRows.isEmpty() ? null : userRows.get(0).get("order_number", String.class);
        return new ShipmentRow(t.get("id", UUID.class), t.get("shipment_reference", String.class), orderId,
                userId, orderNumber, t.get("store_id", UUID.class), t.get("fulfillment_type", String.class),
                t.get("status", String.class), t.get("courier_provider", String.class),
                t.get("tracking_number", String.class), t.get("shipping_fee", BigDecimal.class),
                t.get("subsidy_amount", BigDecimal.class), t.get("tracking_url", String.class),
                t.get("manual_tracking_note", String.class), toInstant(t.get("shipped_at")),
                toInstant(t.get("delivered_at")), toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private void history(UUID orderId, String from, String to, UUID actorId, String role, String note) {
        em.createNativeQuery("""
                INSERT INTO order_status_history (id, order_id, from_status, to_status, actor_id, actor_role, note, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, UUID.randomUUID()).setParameter(2, orderId).setParameter(3, from)
                .setParameter(4, to).setParameter(5, actorId).setParameter(6, role).setParameter(7, note)
                .executeUpdate();
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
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

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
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
}
