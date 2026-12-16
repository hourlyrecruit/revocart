package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.CatalogInternalClient;
import com.revocart.pricingcheckout.client.InventoryInternalClient;
import com.revocart.pricingcheckout.client.OrderInternalClient;
import com.revocart.pricingcheckout.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class CartCheckoutService {

    private final JdbcTemplate jdbc;
    private final CatalogInternalClient catalogClient;
    private final InventoryInternalClient inventoryClient;
    private final OrderInternalClient orderClient;
    private final PricingService pricingService;
    private final ObjectMapper objectMapper;
    private final BigDecimal fallbackShippingFee;

    public CartCheckoutService(JdbcTemplate jdbc,
                               CatalogInternalClient catalogClient,
                               InventoryInternalClient inventoryClient,
                               OrderInternalClient orderClient,
                               PricingService pricingService,
                               ObjectMapper objectMapper,
                               @Value("${revocart.pricing.shipping-fee:0}") BigDecimal shippingFee) {
        this.jdbc = jdbc;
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

        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id, quantity FROM cart_items WHERE cart_id = ? AND product_id = ?", cartId, productId);
        int targetQuantity = quantity;
        if (!existing.isEmpty()) {
            targetQuantity += toInt(existing.get(0).get("quantity"));
        }
        if (targetQuantity > stock) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + stock + " unit(s) are available in stock.");
        }

        BigDecimal price = toDecimal(product.get("price"));
        String currency = product.get("currency") == null ? "INR" : String.valueOf(product.get("currency"));
        UUID categoryId = parseUuid(product.get("categoryId"));
        String hsnSac = product.get("hsnSac") == null ? null : String.valueOf(product.get("hsnSac"));
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO cart_items
                        (id, cart_id, product_id, category_id, hsn_sac, sku, name, brand, image_url, product_type,
                         unit_price, currency, quantity, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """,
                    UUID.randomUUID(), cartId, productId, categoryId, hsnSac,
                    String.valueOf(product.get("sku")), String.valueOf(product.get("name")),
                    String.valueOf(product.get("brand")), product.get("imageUrl"),
                    String.valueOf(product.get("productType")), price, currency, targetQuantity);
        } else {
            UUID itemId = (UUID) existing.get(0).get("id");
            jdbc.update("""
                    UPDATE cart_items
                    SET quantity = ?, unit_price = ?, currency = ?, category_id = COALESCE(?, category_id),
                        updated_at = NOW()
                    WHERE id = ? AND cart_id = ?
                    """, targetQuantity, price, currency, categoryId, itemId, cartId);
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
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT product_id FROM cart_items WHERE id = ? AND cart_id = ?", itemId, cartId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Cart item was not found.");
        }
        UUID productId = (UUID) rows.get(0).get("product_id");
        Map<String, Object> product = catalogClient.getProduct(productId);
        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(product.get("status")))) {
            throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE", "Product is not available for purchase.");
        }
        int stock = availableUnits(productId);
        if (quantity > stock) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + stock + " unit(s) are available in stock.");
        }
        jdbc.update("""
                UPDATE cart_items SET quantity = ?, unit_price = ?, updated_at = NOW()
                WHERE id = ? AND cart_id = ?
                """, quantity, toDecimal(product.get("price")), itemId, cartId);
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse removeItem(UUID customerId, UUID itemId) {
        UUID cartId = ensureCart(customerId);
        int deleted = jdbc.update("DELETE FROM cart_items WHERE id = ? AND cart_id = ?", itemId, cartId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Cart item was not found.");
        }
        touchCart(cartId);
        return buildCart(cartId);
    }

    @Transactional
    public CartResponse clearCart(UUID customerId) {
        UUID cartId = ensureCart(customerId);
        jdbc.update("DELETE FROM cart_items WHERE cart_id = ?", cartId);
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

    public Map<String, Object> placeOrder(UUID customerId, CheckoutRequest request, String idempotencyKey) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Checkout request is required.");
        }
        String key = normalizeIdempotencyKey(idempotencyKey);
        String requestHash = requestHash(request);
        UUID idempotencyRowId = null;
        if (key != null) {
            List<Map<String, Object>> existing = jdbc.queryForList(
                    "SELECT * FROM checkout_idempotency WHERE user_id = ? AND idempotency_key = ?",
                    customerId, key);
            if (!existing.isEmpty()) {
                Map<String, Object> row = existing.get(0);
                if (!requestHash.equals(row.get("request_hash"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used with a different checkout request.");
                }
                if ("COMPLETED".equals(row.get("status")) && row.get("response_payload") != null) {
                    return parseMap(String.valueOf(row.get("response_payload")));
                }
                if ("IN_PROGRESS".equals(row.get("status"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "CHECKOUT_IN_PROGRESS",
                            "Checkout with this idempotency key is already in progress.");
                }
                idempotencyRowId = (UUID) row.get("id");
                jdbc.update("UPDATE checkout_idempotency SET status = 'IN_PROGRESS', updated_at = NOW() WHERE id = ?",
                        idempotencyRowId);
            } else {
                idempotencyRowId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO checkout_idempotency (id, user_id, idempotency_key, request_hash, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'IN_PROGRESS', NOW(), NOW())
                        """, idempotencyRowId, customerId, key, requestHash);
            }
        }

        UUID cartId = findCartId(customerId);
        if (cartId == null) {
            markIdempotencyFailed(idempotencyRowId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        List<CartItemResponse> items = loadItems(cartId);
        if (items.isEmpty()) {
            markIdempotencyFailed(idempotencyRowId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }
        String mode = normalizeMode(request.fulfillmentMode());
        List<OrderLine> orderLines = new ArrayList<>();
        for (CartItemResponse item : items) {
            Map<String, Object> product = catalogClient.getProduct(item.productId());
            if (!"ACTIVE".equalsIgnoreCase(String.valueOf(product.get("status")))) {
                markIdempotencyFailed(idempotencyRowId);
                throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE",
                        item.name() + " is no longer available.");
            }
            BigDecimal unitPrice = toDecimal(product.get("price"));
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            UUID categoryId = parseUuid(product.get("categoryId"));
            orderLines.add(new OrderLine(item.productId(), categoryId, item.sku(), item.name(), item.imageUrl(),
                    item.productType(), unitPrice, item.quantity(), lineTotal));
        }
        CheckoutRequest finalRequest = request;
        if ("PICKUP".equals(mode) && request.shippingAddress() == null) {
            // Pickup orders collect customer contact details without requiring a delivery address.
            finalRequest = new CheckoutRequest(new ShippingAddress(
                    request.pickupContactName() == null ? "Store pickup customer" : request.pickupContactName(),
                    request.pickupContactPhone() == null ? "0000000000" : request.pickupContactPhone(),
                    "Store pickup", null, "Store pickup", "Store pickup", "000000"),
                    request.couponCode(), mode, request.storeId(), request.paymentMethod());
        }
        String state = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().state();
        String city = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().city();
        String pincode = finalRequest.shippingAddress() == null ? null : finalRequest.shippingAddress().pincode();
        PricingService.PricingResult priced;
        try {
            priced = pricingService.price(lineInputs(items), finalRequest.couponCode(), customerId, mode,
                    state, city, pincode);
        } catch (RuntimeException ex) {
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }
        if (priced.shippingQuote() == null && "DELIVERY".equals(mode)) {
            // Shipping zones are optional for backwards compatibility; use configured flat fee fallback.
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
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }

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
                // Best-effort compensation; the original failure is surfaced to the caller.
            }
            pricingService.cancelCoupon(reservationReference);
            markIdempotencyFailed(idempotencyRowId);
            throw ex;
        }
        UUID orderId = parseUuid(order.get("id"));
        pricingService.confirmCoupon(reservationReference, orderId);
        jdbc.update("DELETE FROM cart_items WHERE cart_id = ?", cartId);
        touchCart(cartId);
        if (idempotencyRowId != null) {
            jdbc.update("""
                    UPDATE checkout_idempotency SET status = 'COMPLETED', order_id = ?, response_payload = ?,
                        updated_at = NOW() WHERE id = ?
                    """, orderId, objectMapper.writeValueAsString(order), idempotencyRowId);
        }
        return order;
    }

    private void markIdempotencyFailed(UUID id) {
        if (id != null) {
            jdbc.update("UPDATE checkout_idempotency SET status = 'FAILED', updated_at = NOW() WHERE id = ?", id);
        }
    }

    private List<PricingService.LineInput> lineInputs(List<CartItemResponse> items) {
        return items.stream().map(item -> {
            List<UUID> categories = jdbc.query(
                    "SELECT category_id FROM cart_items WHERE id = ?",
                    (rs, n) -> rs.getObject("category_id", UUID.class), item.id());
            UUID categoryId = categories.isEmpty() ? null : categories.get(0);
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
        Timestamp updated = jdbc.queryForObject("SELECT updated_at FROM carts WHERE id = ?", Timestamp.class, cartId);
        return new CartResponse(cartId, items, itemCount, subtotal, currency,
                updated == null ? null : updated.toInstant());
    }

    private CartResponse emptyCart() {
        return new CartResponse(null, List.of(), 0, BigDecimal.ZERO.setScale(2), "INR", null);
    }

    private List<CartItemResponse> loadItems(UUID cartId) {
        return jdbc.query("""
                SELECT id, product_id, sku, name, brand, image_url, product_type, unit_price, currency, quantity
                FROM cart_items WHERE cart_id = ? ORDER BY created_at ASC
                """, (rs, rowNum) -> {
            BigDecimal unitPrice = rs.getBigDecimal("unit_price");
            int quantity = rs.getInt("quantity");
            return new CartItemResponse(
                    rs.getObject("id", UUID.class),
                    rs.getObject("product_id", UUID.class),
                    rs.getString("sku"),
                    rs.getString("name"),
                    rs.getString("brand"),
                    rs.getString("image_url"),
                    rs.getString("product_type"),
                    unitPrice,
                    rs.getString("currency"),
                    quantity,
                    unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP)
            );
        }, cartId);
    }

    private UUID ensureCart(UUID customerId) {
        UUID existing = findCartId(customerId);
        if (existing != null) {
            return existing;
        }
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO carts (id, customer_id, created_at, updated_at) VALUES (?, ?, NOW(), NOW()) " +
                "ON CONFLICT (customer_id) DO NOTHING", id, customerId);
        UUID resolved = findCartId(customerId);
        return resolved != null ? resolved : id;
    }

    private UUID findCartId(UUID customerId) {
        List<UUID> ids = jdbc.query("SELECT id FROM carts WHERE customer_id = ?",
                (rs, rowNum) -> rs.getObject("id", UUID.class), customerId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private void touchCart(UUID cartId) {
        jdbc.update("UPDATE carts SET updated_at = NOW() WHERE id = ?", cartId);
    }

    private int availableUnits(UUID productId) {
        Map<String, Object> availability = inventoryClient.availability(productId);
        return toInt(availability.get("availableUnits"));
    }

    private Map<String, Object> parseMap(String json) {
        @SuppressWarnings("unchecked")
        Map<String, Object> map = objectMapper.readValue(json, Map.class);
        return map;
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

    private record OrderLine(UUID productId, UUID categoryId, String sku, String name, String imageUrl,
                             String productType, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
    }

    public record CartItemResponse(UUID id, UUID productId, String sku, String name, String brand,
                                   String imageUrl, String productType, BigDecimal unitPrice, String currency,
                                   int quantity, BigDecimal lineTotal) {
    }

    public record CartResponse(UUID cartId, List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                               String currency, Instant updatedAt) {
    }

    public record CheckoutPreviewResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                                          BigDecimal shippingFee, BigDecimal total, String currency,
                                          BigDecimal discountAmount, BigDecimal couponDiscountAmount,
                                          BigDecimal taxAmount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                                          BigDecimal igstAmount, String couponCode, String fulfillmentMode,
                                          String shippingZoneName, Integer etaMinDays, Integer etaMaxDays) {
        public CheckoutPreviewResponse(List<CartItemResponse> items, int itemCount, BigDecimal subtotal,
                                       BigDecimal shippingFee, BigDecimal total, String currency) {
            this(items, itemCount, subtotal, shippingFee, total, currency, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, "DELIVERY",
                    null, null, null);
        }
    }

    public record ShippingAddress(String fullName, String phone, String line1, String line2, String city,
                                  String state, String pincode) {
    }

    public record CheckoutRequest(ShippingAddress shippingAddress, String couponCode, String fulfillmentMode,
                                  UUID storeId, String paymentMethod, String pickupContactName,
                                  String pickupContactPhone) {
        public CheckoutRequest(ShippingAddress shippingAddress) {
            this(shippingAddress, null, "DELIVERY", null, null, null, null);
        }

        public CheckoutRequest(ShippingAddress shippingAddress, String couponCode, String fulfillmentMode,
                               UUID storeId, String paymentMethod) {
            this(shippingAddress, couponCode, fulfillmentMode, storeId, paymentMethod, null, null);
        }

        public CheckoutRequest {
            String mode = fulfillmentMode == null || fulfillmentMode.isBlank() ? "DELIVERY"
                    : fulfillmentMode.trim().toUpperCase(Locale.ROOT);
            if (!"DELIVERY".equals(mode) && !"PICKUP".equals(mode)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULFILLMENT_MODE",
                        "Fulfillment mode must be DELIVERY or PICKUP.");
            }
            fulfillmentMode = mode;
            if ("DELIVERY".equals(mode)) {
                if (shippingAddress == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                            "Shipping address is required.");
                }
                require(shippingAddress.fullName(), "Full name is required.");
                require(shippingAddress.phone(), "Phone number is required.");
                require(shippingAddress.line1(), "Address line 1 is required.");
                require(shippingAddress.city(), "City is required.");
                require(shippingAddress.state(), "State is required.");
                require(shippingAddress.pincode(), "Pincode is required.");
            } else if (storeId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Store is required for store pickup.");
            }
        }

        private static void require(String value, String message) {
            if (value == null || value.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
            }
        }
    }
}
