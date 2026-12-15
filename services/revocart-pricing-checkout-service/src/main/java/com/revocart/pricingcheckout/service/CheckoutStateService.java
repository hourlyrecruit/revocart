package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.response.CheckoutResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutSummary;
import com.revocart.pricingcheckout.entity.*;
import com.revocart.pricingcheckout.exception.ServiceException;
import com.revocart.pricingcheckout.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class CheckoutStateService {
    private final CheckoutSessionRepository checkouts;
    private final CheckoutLineSnapshotRepository lines;
    private final PromotionRepository promotions;
    private final CouponRedemptionRepository redemptions;
    private final CartRepository carts;
    private final CartItemRepository cartItems;
    private final ProcessedEventRepository processedEvents;
    private final OutboxEventRepository outbox;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public CheckoutStateService(CheckoutSessionRepository checkouts, CheckoutLineSnapshotRepository lines,
                                PromotionRepository promotions, CouponRedemptionRepository redemptions,
                                CartRepository carts, CartItemRepository cartItems,
                                ProcessedEventRepository processedEvents, OutboxEventRepository outbox,
                                tools.jackson.databind.ObjectMapper objectMapper) {
        this.checkouts = checkouts; this.lines = lines; this.promotions = promotions;
        this.redemptions = redemptions; this.carts = carts; this.cartItems = cartItems;
        this.processedEvents = processedEvents; this.outbox = outbox; this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public CheckoutSession existing(UUID buyerId, String key, String fingerprint) {
        CheckoutSession existing = checkouts.findByBuyerIdAndIdempotencyKey(buyerId, key).orElse(null);
        if (existing != null && !existing.getRequestFingerprint().equals(fingerprint)) {
            throw ServiceException.conflict("Idempotency-Key was already used with a different checkout request.");
        }
        return existing;
    }

    @Transactional
    public BeginResult begin(UUID buyerId, UUID cartId, String key, String fingerprint,
                             CheckoutRequest request, Calculation calculation) {
        CheckoutSession existing = checkouts.findByBuyerIdAndIdempotencyKey(buyerId, key).orElse(null);
        if (existing != null) {
            if (!existing.getRequestFingerprint().equals(fingerprint)) {
                throw ServiceException.conflict("Idempotency-Key was already used with a different checkout request.");
            }
            return new BeginResult(existing, false);
        }
        CheckoutSession checkout = checkouts.saveAndFlush(new CheckoutSession(buyerId, cartId, key, fingerprint,
                calculation.summary().currency(), calculation.summary().subtotal(),
                calculation.summary().discountTotal(), calculation.summary().taxTotal(),
                calculation.summary().shippingFee(), calculation.summary().grandTotal(),
                calculation.couponCode()));
        calculation.lines().forEach(line -> lines.save(new CheckoutLineSnapshot(checkout.getId(),
                line.productId(), line.quantity(), line.unitPrice(), line.discountAmount(), line.lineTotal())));
        if (calculation.couponCode() != null) reserveCoupon(calculation.couponCode(), buyerId, checkout.getId());
        return new BeginResult(checkout, true);
    }

    private void reserveCoupon(String code, UUID buyerId, UUID checkoutId) {
        Promotion coupon = promotions.lockByCode(code)
                .orElseThrow(() -> ServiceException.invalid("Coupon code is not valid."));
        Instant now = Instant.now();
        if (!coupon.isActive() || !"COUPON".equals(coupon.getPromotionType()) || coupon.getStartsAt().isAfter(now)
                || (coupon.getEndsAt() != null && !coupon.getEndsAt().isAfter(now))) {
            throw ServiceException.invalid("Coupon code is not currently valid.");
        }
        if (coupon.getMaxTotalUses() != null
                && coupon.getRedeemedUses() + coupon.getReservedUses() >= coupon.getMaxTotalUses()) {
            throw ServiceException.conflict("Coupon usage limit has been reached.");
        }
        long buyerUsage = redemptions.countByPromotionIdAndBuyerIdAndStatusIn(
                coupon.getId(), buyerId, List.of("RESERVED", "REDEEMED"));
        if (coupon.getMaxUsesPerBuyer() != null && buyerUsage >= coupon.getMaxUsesPerBuyer()) {
            throw ServiceException.conflict("Buyer coupon usage limit has been reached.");
        }
        coupon.reserve();
        redemptions.save(new CouponRedemption(coupon.getId(), buyerId, checkoutId));
    }

    @Transactional
    public void recordReservation(UUID checkoutId, UUID reservationId) {
        checkouts.lockById(checkoutId).orElseThrow(() -> ServiceException.notFound("Checkout not found."))
                .setReservationId(reservationId);
    }

    @Transactional
    public void recordOrder(UUID checkoutId, UUID orderId) {
        checkouts.lockById(checkoutId).orElseThrow(() -> ServiceException.notFound("Checkout not found."))
                .setOrderId(orderId);
    }

    @Transactional
    public void recordPayment(UUID checkoutId, UUID paymentId, String gatewayOrderRef, Instant expiresAt) {
        CheckoutSession checkout = checkouts.lockById(checkoutId)
                .orElseThrow(() -> ServiceException.notFound("Checkout not found."));
        checkout.setPayment(paymentId, gatewayOrderRef, expiresAt);
        checkout.setStatus("AWAITING_PAYMENT");
    }

    @Transactional
    public void rejectCheckout(UUID checkoutId) {
        CheckoutSession checkout = checkouts.lockById(checkoutId)
                .orElseThrow(() -> ServiceException.notFound("Checkout not found."));
        checkout.setStatus("FAILED");
        releaseCoupon(checkoutId);
    }

    @Transactional
    public void consumePaymentEvent(UUID eventId, UUID orderId, boolean captured) {
        if (processedEvents.existsById(new ProcessedEventId(eventId, "pricing-checkout-payment-v1"))) return;
        CheckoutSession checkout = checkouts.findByOrderId(orderId).flatMap(c -> checkouts.lockById(c.getId())).orElse(null);
        processedEvents.save(new ProcessedEvent(eventId, "pricing-checkout-payment-v1"));
        if (checkout == null || !List.of("AWAITING_PAYMENT", "RESERVING_INVENTORY").contains(checkout.getStatus())) return;
        if (captured) {
            checkout.setStatus("COMPLETED");
            Cart cart = carts.findById(checkout.getCartId()).orElse(null);
            if (cart != null) {
                cartItems.deleteByCartId(cart.getId());
                cart.checkedOut();
            }
            redemptions.findByCheckoutId(checkout.getId()).ifPresent(redemption -> {
                if ("RESERVED".equals(redemption.getStatus())) {
                    promotions.findById(redemption.getPromotionId()).ifPresent(Promotion::redeem);
                    redemption.setStatus("REDEEMED");
                }
            });
            emit("CheckoutCompleted", "revocart.checkout.lifecycle.v1", checkout.getId(),
                    "{\"eventType\":\"CheckoutCompleted\",\"checkoutId\":\"" + checkout.getId() + "\",\"orderId\":\"" + orderId + "\"}");
        } else {
            checkout.setStatus("FAILED");
            releaseCoupon(checkout.getId());
        }
    }

    private void releaseCoupon(UUID checkoutId) {
        redemptions.findByCheckoutId(checkoutId).ifPresent(redemption -> {
            if ("RESERVED".equals(redemption.getStatus())) {
                promotions.findById(redemption.getPromotionId()).ifPresent(Promotion::release);
                redemption.setStatus("RELEASED");
            }
        });
    }

    private void emit(String eventType, String topic, UUID aggregateId, String payload) {
        outbox.save(new OutboxEvent(eventType, topic, aggregateId, payload));
    }

    public static String fingerprint(UUID cartId, CheckoutRequest request) {
        try {
            String content = cartId + "|" + request.couponCode() + "|" + request.fullName() + "|" + request.addressLine1() + "|"
                    + request.addressLine2() + "|" + request.city() + "|" + request.state() + "|"
                        + request.postalCode() + "|" + request.countryCode() + "|" + request.phone();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not fingerprint checkout request.", ex);
        }
    }

    public static CheckoutResponse response(CheckoutSession checkout) {
        return new CheckoutResponse(checkout.getId(), checkout.getOrderId(), checkout.getPaymentIntentId(),
                checkout.getGatewayOrderRef(), checkout.getStatus(),
                new CheckoutSummary(checkout.getSubtotal(), checkout.getDiscountTotal(), checkout.getTaxTotal(),
                        checkout.getShippingFee(), checkout.getGrandTotal(), checkout.getCurrency()),
                checkout.getExpiresAt());
    }

    public record Calculation(CheckoutSummary summary, String couponCode, UUID couponPromotionId,
                              List<CalculatedLine> lines) {}
    public record BeginResult(CheckoutSession checkout, boolean created) {}
    public record CalculatedLine(UUID productId, int quantity, BigDecimal unitPrice,
                                 BigDecimal discountAmount, BigDecimal lineTotal, String sku,
                                 String title, String productType, String refurbishmentGrade) {}
}
