package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.client.CatalogInternalClient;
import com.revocart.pricingcheckout.client.InventoryInternalClient;
import com.revocart.pricingcheckout.client.OrderInternalClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.request.ShippingAddress;
import com.revocart.pricingcheckout.dto.response.CartItemResponse;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutPreviewResponse;
import com.revocart.pricingcheckout.exception.ApiException;
import com.revocart.pricingcheckout.mapper.CartMapper;
import com.revocart.pricingcheckout.config.CorrelationIdFilter;
import com.revocart.pricingcheckout.service.PricingService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Repository
public class CartCheckoutRepository {

    private final EntityManager em;
    private final CatalogInternalClient catalogClient;
    private final InventoryInternalClient inventoryClient;
    private final OrderInternalClient orderClient;
    private final PricingService pricingService;
    private final ObjectMapper objectMapper;
    private final BigDecimal fallbackShippingFee;

    public CartCheckoutRepository(EntityManager em,
                                 CatalogInternalClient catalogClient,
                                 InventoryInternalClient inventoryClient,
                                 OrderInternalClient orderClient,
                                 PricingService pricingService,
                                 ObjectMapper objectMapper,
                                 @Value("${revocart.pricing.shipping-fee:0}") BigDecimal shippingFee) {
        this.em = em;
        this.catalogClient = catalogClient;
        this.inventoryClient = inventoryClient;
        this.orderClient = orderClient;
        this.pricingService = pricingService;
        this.objectMapper = objectMapper;
        this.fallbackShippingFee = shippingFee;
    }

    @Transactional
    public CartResponse getCart(UUID customerId) {
        UUID cartId = ensureCart(customerId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse addItem(UUID customerId, UUID productId, int quantity) {
        if (quantity < 1 || quantity > 20) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Quantity must be between 1 and 20.");
        }
        Map<String, Object> product = catalogClient.getProduct(productId);
        String status = String.valueOf(product.get("status"));
        if (!"ACTIVE".equalsIgnoreCase(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE", "Product is not available for purchase.");
        }
        int stock = availableUnits(productId);
        UUID cartId = ensureCart(customerId);

        List<Tuple> existingTuples = queryTuples(
                "SELECT id, quantity FROM cart_items WHERE cart_id = ? AND product_id = ?", cartId, productId);
        int targetQuantity = quantity;
        UUID existingItemId = null;
        Integer existingQty = null;
        if (!existingTuples.isEmpty()) {
            existingItemId = existingTuples.get(0).get("id", UUID.class);
            existingQty = ((Number) existingTuples.get(0).get("quantity")).intValue();
            targetQuantity += existingQty;
        }
        if (targetQuantity > stock) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + stock + " unit(s) are available in stock.");
        }

        BigDecimal price = toDecimal(product.get("price"));
        String currency = product.get("currency") == null ? "INR" : String.valueOf(product.get("currency"));
        String category = product.get("category") == null ? null : String.valueOf(product.get("category"));
        String hsnSac = product.get("hsnSac") == null ? null : String.valueOf(product.get("hsnSac"));
        if (existingItemId == null) {
            em.createNativeQuery("""
                    INSERT INTO cart_items
                        (id, cart_id, product_id, category_id, category, hsn_sac, sku, name, brand, image_url, product_type,
                         unit_price, currency, quantity, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)
                    .setParameter(1, UUID.randomUUID())
                    .setParameter(2, cartId)
                    .setParameter(3, productId)
                    .setParameter(4, null)
                    .setParameter(5, category)
                    .setParameter(6, hsnSac)
                    .setParameter(7, String.valueOf(product.get("sku")))
                    .setParameter(8, String.valueOf(product.get("name")))
                    .setParameter(9, String.valueOf(product.get("brand")))
                    .setParameter(10, product.get("imageUrl"))
                    .setParameter(11, String.valueOf(product.get("productType")))
                    .setParameter(12, price)
                    .setParameter(13, currency)
                    .setParameter(14, targetQuantity)
                    .executeUpdate();
        } else {
            em.createNativeQuery("""
                    UPDATE cart_items
                    SET quantity = ?, unit_price = ?, currency = ?, category = COALESCE(?, category),
                        updated_at = NOW()
                    WHERE id = ? AND cart_id = ?
                    """)
                    .setParameter(1, targetQuantity)
                    .setParameter(2, price)
                    .setParameter(3, currency)
                    .setParameter(4, category)
                    .setParameter(5, existingItemId)
                    .setParameter(6, cartId)
                    .executeUpdate();
        }
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse updateItem(UUID customerId, UUID itemId, int quantity) {
        if (quantity < 1 || quantity > 20) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Quantity must be between 1 and 20.");
        }
        UUID cartId = ensureCart(customerId);
        List<Tuple> rows = queryTuples(
                "SELECT product_id FROM cart_items WHERE id = ? AND cart_id = ?", itemId, cartId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Cart item was not found.");
        }
        UUID productId = rows.get(0).get("product_id", UUID.class);
        Map<String, Object> product = catalogClient.getProduct(productId);
        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(product.get("status")))) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE", "Product is not available for purchase.");
        }
        int stock = availableUnits(productId);
        if (quantity > stock) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + stock + " unit(s) are available in stock.");
        }
        em.createNativeQuery("""
                UPDATE cart_items SET quantity = ?, unit_price = ?, updated_at = NOW()
                WHERE id = ? AND cart_id = ?
                """)
                .setParameter(1, quantity)
                .setParameter(2, toDecimal(product.get("price")))
                .setParameter(3, itemId)
                .setParameter(4, cartId)
                .executeUpdate();
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse removeItem(UUID customerId, UUID itemId) {
        UUID cartId = ensureCart(customerId);
        int deleted = em.createNativeQuery("DELETE FROM cart_items WHERE id = ? AND cart_id = ?")
                .setParameter(1, itemId).setParameter(2, cartId).executeUpdate();
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Cart item was not found.");
        }
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse clearCart(UUID customerId) {
        UUID cartId = ensureCart(customerId);
        em.createNativeQuery("DELETE FROM cart_items WHERE cart_id = ?").setParameter(1, cartId).executeUpdate();
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(UUID customerId) {
        return preview(customerId, null, "DELIVERY", null, null, null, null);
    }

    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(UUID customerId, String couponCode, String fulfillmentMode,
                                           UUID storeId, String state, String city, String pincode) {
        UUID cartId = findCartId(customerId);
        CartResponse cart = cartId == null ? emptyCart() : buildCart(cartId);
        if (cart.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        String mode = normalizeMode(fulfillmentMode);
        PricingService.PricingResult priced = pricingService.price(lineInputs(cart.items()), couponCode, customerId,
                mode, state, city, pincode);
        return new CheckoutPreviewResponse(cart.items(), cart.itemCount(), priced.subtotal(),
                priced.shippingFee(), priced.payable(), cart.currency(),
                priced.totalDiscount(), priced.couponDiscount(), priced.totalTax(), priced.cgst(),
                priced.sgst(), priced.igst(), priced.couponCode(), mode,
                priced.shippingQuote() == null ? null : priced.shippingQuote().zoneName(),
                priced.shippingQuote() == null ? null : priced.shippingQuote().etaMinDays(),
                priced.shippingQuote() == null ? null : priced.shippingQuote().etaMaxDays());
    }

    public Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request) {
        return placeOrder(customerId, request, null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request, String idempotencyKey) {
        String key = normalizeIdempotencyKey(idempotencyKey);
        UUID idempotencyRowId = null;
        if (key != null) {
            List<Tuple> existingTuples = queryTuples(
                    "SELECT id, status, order_id, response_payload FROM checkout_idempotency WHERE user_id = ? AND idempotency_key = ?",
                    customerId, key);
            if (!existingTuples.isEmpty()) {
                Tuple row = existingTuples.get(0);
                String status = String.valueOf(row.get("status"));
                if ("COMPLETED".equals(status)) {
                    String payload = (String) row.get("response_payload");
                    if (payload != null) {
                        try {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> parsed = objectMapper.readValue(payload, Map.class);
                            return parsed;
                        } catch (Exception ignored) {
                        }
                    }
                }
                if ("IN_PROGRESS".equals(status)) {
                    throw new ApiException(HttpStatus.CONFLICT, "CHECKOUT_IN_PROGRESS",
                            "A checkout with this idempotency key is already in progress.");
                }
                if ("FAILED".equals(status)) {
                    // allow retry
                }
            }
            idempotencyRowId = UUID.randomUUID();
            String requestHash = requestHash(request);
            em.createNativeQuery("""
                    INSERT INTO checkout_idempotency (id, idempotency_key, user_id, request_hash, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'IN_PROGRESS', NOW(), NOW())
                    ON CONFLICT (user_id, idempotency_key) DO NOTHING
                    """)
                    .setParameter(1, idempotencyRowId)
                    .setParameter(2, key)
                    .setParameter(3, customerId)
                    .setParameter(4, requestHash)
                    .executeUpdate();
        }

        UUID sagaId = UUID.randomUUID();
        startCheckoutSaga(sagaId, customerId, null, null, "STARTED", "VALIDATE_CART", null, null);

        UUID cartId = findCartId(customerId);
        if (cartId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        List<CartItemResponse> items = loadItems(cartId);
        if (items.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }

        List<OrderLine> orderLines = new ArrayList<>();
        for (CartItemResponse item : items) {
            BigDecimal unitPrice = item.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            String category = null;
            List<Tuple> catTuples = queryTuples("SELECT category FROM cart_items WHERE id = ?", item.id());
            if (!catTuples.isEmpty()) {
                category = catTuples.get(0).get("category", String.class);
            }
            orderLines.add(new OrderLine(item.productId(), null, item.sku(), item.name(), item.imageUrl(),
                    item.productType(), unitPrice, item.quantity(), lineTotal, category));
        }
        CheckoutRequest finalRequest = request;
        if ("PICKUP".equals(request.fulfillmentMode()) && request.shippingAddress() == null) {
        }
        String mode = request.fulfillmentMode() == null || request.fulfillmentMode().isBlank()
                ? "DELIVERY" : request.fulfillmentMode().trim().toUpperCase(Locale.ROOT);

        if ("PICKUP".equals(mode) && request.shippingAddress() == null) {
            finalRequest = new CheckoutRequest(new ShippingAddress(
                    request.pickupContactName() == null ? "Store pickup customer" : request.pickupContactName(),
                    request.pickupContactPhone() == null ? "0000000000" : request.pickupContactPhone(),
                    "Store pickup", null, "Store pickup", "Store pickup", "000000"),
                    request.couponCode(), mode, request.storeId(), request.paymentMethod(),
                    request.pickupContactName(), request.pickupContactPhone());
        }
        String state = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().state();
        String city = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().city();
        String pincode = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().pincode();
        PricingService.PricingResult priced;
        try {
            priced = pricingService.price(lineInputs(items), finalRequest.couponCode(), customerId, mode,
                    state, city, pincode);
        } catch (RuntimeException ex) {
            updateCheckoutSaga(sagaId, null, null, "FAILED", "PRICE", ex.getMessage(), "NONE");
            enqueueCheckoutOutbox("revocart.checkout.v1", "CheckoutFailed", "checkout",
                    Map.of("status", "FAILED", "reason", String.valueOf(ex.getMessage())));
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }
        if (priced.shippingQuote() == null && "DELIVERY".equals(mode)) {
            BigDecimal fallback = fallbackShippingFee.setScale(2, RoundingMode.HALF_UP);
            priced = new PricingService.PricingResult(priced.lines(), priced.subtotal(), priced.totalDiscount(),
                    priced.couponDiscount(), priced.totalTax(), priced.cgst(), priced.sgst(), priced.igst(),
                    fallback, priced.subtotal().subtract(priced.totalDiscount()).add(priced.totalTax()).add(fallback),
                    priced.couponId(), priced.couponCode(), null, priced.gst());
        }
        String reservationReference = "CHK-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        try {
            pricingService.reserveCoupon(priced.couponId(), customerId, reservationReference,
                    priced.couponDiscount());
            List<Map<String, Object>> reservationItems = orderLines.stream().map(line -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("catalogProductId", line.productId().toString());
                item.put("quantity", line.quantity());
                return item;
            }).toList();
            Map<String, Object> reservationRequest = new LinkedHashMap<>();
            reservationRequest.put("reservationReference", reservationReference);
            reservationRequest.put("referenceType", "CHECKOUT");
            reservationRequest.put("customerId", customerId.toString());
            reservationRequest.put("items", reservationItems);
            if ("PICKUP".equals(mode) && finalRequest.storeId() != null) {
                reservationRequest.put("storeId", finalRequest.storeId().toString());
            }
            inventoryClient.reserve(reservationRequest);
        } catch (RuntimeException ex) {
            pricingService.cancelCoupon(reservationReference);
            updateCheckoutSaga(sagaId, null, reservationReference, "FAILED", "RESERVE_INVENTORY", ex.getMessage(), "COUPON_CANCELLED");
            enqueueCheckoutOutbox("revocart.checkout.v1", "CheckoutFailed", reservationReference,
                    Map.of("reservationReference", reservationReference, "status", "FAILED", "reason", String.valueOf(ex.getMessage())));
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }

        updateCheckoutSaga(sagaId, null, reservationReference, "IN_PROGRESS", "CREATE_ORDER", null, null);

        Map<String, Object> orderRequest = new LinkedHashMap<>();
        orderRequest.put("userId", customerId.toString());
        orderRequest.put("reservationReference", reservationReference);
        List<PricingService.PricedLine> pricedLines = priced.lines();
        List<Map<String, Object>> orderItems = new ArrayList<>();
        for (int i = 0; i < orderLines.size(); i++) {
            OrderLine line = orderLines.get(i);
            PricingService.PricedLine pricedLine = i < pricedLines.size() ? pricedLines.get(i) : null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("productId", line.productId().toString());
            m.put("sku", line.sku());
            m.put("name", line.name());
            m.put("imageUrl", line.imageUrl());
            m.put("productType", line.productType());
            m.put("unitPrice", line.unitPrice());
            m.put("quantity", line.quantity());
            m.put("lineTotal", line.lineTotal());
            if (line.category() != null) {
                m.put("category", line.category());
            }
            if (pricedLine != null) {
                m.put("hsnSac", pricedLine.taxRate().hsnSac());
                m.put("gstRate", pricedLine.taxRate().gstRate());
            }
            orderItems.add(m);
        }
        orderRequest.put("items", orderItems);
        orderRequest.put("subtotal", priced.subtotal());
        orderRequest.put("shippingFee", priced.shippingFee());
        orderRequest.put("total", priced.payable());
        orderRequest.put("discountAmount", priced.totalDiscount());
        orderRequest.put("couponDiscountAmount", priced.couponDiscount());
        orderRequest.put("taxAmount", priced.totalTax());
        orderRequest.put("cgstAmount", priced.cgst());
        orderRequest.put("sgstAmount", priced.sgst());
        orderRequest.put("igstAmount", priced.igst());
        orderRequest.put("couponCode", priced.couponCode());
        orderRequest.put("fulfillmentMode", mode);
        orderRequest.put("storeId", "PICKUP".equals(mode) && finalRequest.storeId() != null
                ? finalRequest.storeId().toString() : null);
        orderRequest.put("currency", items.get(0).currency());
        orderRequest.put("shippingAddress", finalRequest.shippingAddress());

        Map<String, Object> order;
        try {
            order = orderClient.createOrder(orderRequest, key);
        } catch (RuntimeException ex) {
            try {
                inventoryClient.release(reservationReference, "Order creation failed after checkout reservation.");
            } catch (RuntimeException ignored) {
            }
            pricingService.cancelCoupon(reservationReference);
            updateCheckoutSaga(sagaId, null, reservationReference, "FAILED", "CREATE_ORDER", ex.getMessage(), "INVENTORY_RELEASED_AND_COUPON_CANCELLED");
            enqueueCheckoutOutbox("revocart.checkout.v1", "CheckoutFailed", reservationReference,
                    Map.of("reservationReference", reservationReference, "status", "FAILED", "reason", String.valueOf(ex.getMessage())));
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }
        UUID orderId = parseUuid(order.get("id"));
        updateCheckoutSaga(sagaId, orderId, reservationReference, "IN_PROGRESS", "CONFIRM_COUPON", null, null);
        pricingService.confirmCoupon(reservationReference, orderId);
        em.createNativeQuery("DELETE FROM cart_items WHERE cart_id = ?").setParameter(1, cartId).executeUpdate();
        touchCart(cartId);
        updateCheckoutSaga(sagaId, orderId, reservationReference, "COMPLETED", "COMPLETED", null, "NONE");
        enqueueCheckoutOutbox("revocart.checkout.v1", "CheckoutCompleted", String.valueOf(orderId),
                Map.of("orderId", String.valueOf(orderId), "reservationReference", reservationReference, "status", "COMPLETED"));

        if (idempotencyRowId != null) {
            em.createNativeQuery("""
                    UPDATE checkout_idempotency SET status = 'COMPLETED', order_id = ?, response_payload = ?,
                        updated_at = NOW() WHERE id = ?
                    """)
                    .setParameter(1, orderId)
                    .setParameter(2, objectMapper.writeValueAsString(order))
                    .setParameter(3, idempotencyRowId)
                    .executeUpdate();
        }
        return order;
    }

    private void startCheckoutSaga(UUID sagaId, UUID userId, UUID orderId, String reservationReference,
                                   String status, String step, String failureReason, String compensationStatus) {
        try {
            em.createNativeQuery("""
                    INSERT INTO checkout_saga (id, user_id, order_id, reservation_reference, status, current_step,
                                               failure_reason, compensation_status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)
                    .setParameter(1, sagaId)
                    .setParameter(2, userId)
                    .setParameter(3, orderId)
                    .setParameter(4, reservationReference)
                    .setParameter(5, status)
                    .setParameter(6, step)
                    .setParameter(7, failureReason)
                    .setParameter(8, compensationStatus)
                    .executeUpdate();
        } catch (RuntimeException ignored) {
        }
    }

    private void updateCheckoutSaga(UUID sagaId, UUID orderId, String reservationReference, String status,
                                    String step, String failureReason, String compensationStatus) {
        try {
            em.createNativeQuery("""
                    UPDATE checkout_saga
                    SET order_id = COALESCE(?, order_id), reservation_reference = COALESCE(?, reservation_reference),
                        status = ?, current_step = ?, failure_reason = ?, compensation_status = ?, updated_at = NOW()
                    WHERE id = ?
                    """)
                    .setParameter(1, orderId)
                    .setParameter(2, reservationReference)
                    .setParameter(3, status)
                    .setParameter(4, step)
                    .setParameter(5, failureReason)
                    .setParameter(6, compensationStatus)
                    .setParameter(7, sagaId)
                    .executeUpdate();
        } catch (RuntimeException ignored) {
        }
    }

    private void enqueueCheckoutOutbox(String topic, String eventType, String aggregateId, Map<String, Object> payload) {
        try {
            String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);
            Map<String, Object> envelope = new LinkedHashMap<>();
            UUID eventId = UUID.randomUUID();
            envelope.put("eventId", eventId);
            envelope.put("eventType", eventType);
            envelope.put("eventVersion", "1.0");
            envelope.put("occurredAt", java.time.Instant.now().toString());
            envelope.put("producer", "revocart-pricing-checkout-service");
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

    private void markIdempotencyFailed(UUID id) {
        if (id != null) {
            em.createNativeQuery("UPDATE checkout_idempotency SET status = 'FAILED', updated_at = NOW() WHERE id = ?")
                    .setParameter(1, id).executeUpdate();
        }
    }

    private List<PricingService.LineInput> lineInputs(List<CartItemResponse> items) {
        return items.stream().map(item -> {
            List<Tuple> catTuples = queryTuples("SELECT category_id FROM cart_items WHERE id = ?", item.id());
            UUID categoryId = catTuples.isEmpty() ? null : catTuples.get(0).get("category_id", UUID.class);
            return new PricingService.LineInput(item.productId(), categoryId, item.sku(), item.name(),
                    item.imageUrl(), item.productType(), item.unitPrice(), item.quantity());
        }).toList();
    }

    private CartResponse buildCart(UUID cartId) {
        List<CartItemResponse> items = loadItems(cartId);
        BigDecimal subtotal = items.stream()
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        int itemCount = items.stream().mapToInt(CartItemResponse::quantity).sum();
        String currency = items.isEmpty() ? "INR" : items.get(0).currency();
        List<Tuple> updatedTuples = queryTuples("SELECT updated_at FROM carts WHERE id = ?", cartId);
        Instant updated = null;
        if (!updatedTuples.isEmpty()) {
            updated = toInstant(updatedTuples.get(0).get("updated_at"));
        }
        return new CartResponse(cartId, items, itemCount, subtotal, currency, updated);
    }

    private CartResponse emptyCart() {
        return new CartResponse(null, List.of(), 0, BigDecimal.ZERO.setScale(2), "INR", null);
    }

    private List<CartItemResponse> loadItems(UUID cartId) {
        List<Tuple> rows = queryTuples("""
                SELECT id, product_id, sku, name, brand, image_url, product_type, unit_price, currency, quantity
                FROM cart_items WHERE cart_id = ? ORDER BY created_at ASC
                """, cartId);
        List<CartItemResponse> out = new ArrayList<>();
        for (Tuple t : rows) {
            out.add(CartMapper.mapCartItem(t));
        }
        return out;
    }

    private UUID ensureCart(UUID customerId) {
        UUID existing = findCartId(customerId);
        if (existing != null) {
            return existing;
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("INSERT INTO carts (id, customer_id, created_at, updated_at) VALUES (?, ?, NOW(), NOW()) " +
                "ON CONFLICT (customer_id) DO NOTHING")
                .setParameter(1, id).setParameter(2, customerId).executeUpdate();
        UUID resolved = findCartId(customerId);
        return resolved != null ? resolved : id;
    }

    private UUID findCartId(UUID customerId) {
        List<Tuple> ids = queryTuples("SELECT id FROM carts WHERE customer_id = ?", customerId);
        if (ids.isEmpty()) return null;
        return ids.get(0).get("id", UUID.class);
    }

    private void touchCart(UUID cartId) {
        em.createNativeQuery("UPDATE carts SET updated_at = NOW() WHERE id = ?").setParameter(1, cartId).executeUpdate();
    }

    private int availableUnits(UUID productId) {
        Map<String, Object> availability = inventoryClient.availability(productId);
        return toInt(availability.get("availableUnits"));
    }

    private String requestHash(CheckoutRequest request) {
        ShippingAddress a = request.shippingAddress();
        String source = String.join("|",
                a == null ? "" : String.valueOf(a.fullName()), a == null ? "" : String.valueOf(a.phone()),
                a == null ? "" : String.valueOf(a.line1()), a == null ? "" : String.valueOf(a.line2()),
                a == null ? "" : String.valueOf(a.city()), a == null ? "" : String.valueOf(a.state()),
                a == null ? "" : String.valueOf(a.pincode()),
                String.valueOf(request.couponCode()), String.valueOf(request.fulfillmentMode()),
                String.valueOf(request.storeId()), String.valueOf(request.paymentMethod()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash checkout request.", ex);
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

    private String normalizeMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return "DELIVERY";
        }
        String normalized = mode.trim().toUpperCase(Locale.ROOT);
        if (!"DELIVERY".equals(normalized) && !"PICKUP".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULFILLMENT_MODE",
                    "Fulfillment mode must be DELIVERY or PICKUP.");
        }
        return normalized;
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

    private int toInt(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return q.getResultList();
    }

    private record OrderLine(UUID productId, UUID categoryId, String sku, String name, String imageUrl,
                             String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal,
                             String category) {
        public OrderLine(UUID productId, UUID categoryId, String sku, String name, String imageUrl,
                         String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
            this(productId, categoryId, sku, name, imageUrl, productType, unitPrice, quantity, lineTotal, null);
        }
    }
}