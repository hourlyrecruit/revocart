package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.PeerServiceClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.dto.response.CheckoutResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutSummary;
import com.revocart.pricingcheckout.entity.Cart;
import com.revocart.pricingcheckout.entity.CartItem;
import com.revocart.pricingcheckout.entity.Promotion;
import com.revocart.pricingcheckout.exception.ServiceException;
import com.revocart.pricingcheckout.repository.CartItemRepository;
import com.revocart.pricingcheckout.repository.PromotionRepository;
import com.revocart.pricingcheckout.repository.RetailPriceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
public class CheckoutService {
    private final CartService cartService;
    private final CartItemRepository cartItems;
    private final RetailPriceRepository prices;
    private final PromotionRepository promotions;
    private final CheckoutStateService state;
    private final PeerServiceClient peers;
    private final String currency;
    private final BigDecimal taxRatePercent;
    private final BigDecimal shippingFee;

    public CheckoutService(CartService cartService, CartItemRepository cartItems, RetailPriceRepository prices,
                           PromotionRepository promotions, CheckoutStateService state, PeerServiceClient peers,
                           @Value("${revocart.pricing.currency:INR}") String currency,
                           @Value("${revocart.checkout.tax-rate-percent:0}") BigDecimal taxRatePercent,
                           @Value("${revocart.checkout.shipping-fee:0.00}") BigDecimal shippingFee) {
        this.cartService = cartService; this.cartItems = cartItems; this.prices = prices;
        this.promotions = promotions; this.state = state; this.peers = peers;
        this.currency = currency; this.taxRatePercent = taxRatePercent; this.shippingFee = shippingFee;
    }

    public CheckoutSummary preview(UUID buyerId, CheckoutRequest request) {
        Cart cart = cartService.ownedActiveCart(buyerId);
        CheckoutStateService.Calculation calculation = calculate(cart, request);
        return calculation.summary();
    }

    public CheckoutResponse confirm(UUID buyerId, String idempotencyKey, CheckoutRequest request) {
        Cart cart = cartService.ownedActiveCart(buyerId);
        String fingerprint = CheckoutStateService.fingerprint(cart.getId(), request);
        var existing = state.existing(buyerId, idempotencyKey, fingerprint);
        if (existing != null) {
            if (List.of("AWAITING_PAYMENT", "COMPLETED", "FAILED").contains(existing.getStatus())) {
                return CheckoutStateService.response(existing);
            }
            throw ServiceException.conflict("Checkout with this key is already processing; no duplicate downstream calls were made.");
        }

        CheckoutStateService.Calculation calculation = calculate(cart, request);
        CheckoutStateService.BeginResult begun = state.begin(buyerId, cart.getId(), idempotencyKey,
                fingerprint, request, calculation);
        if (!begun.created()) {
            if (List.of("AWAITING_PAYMENT", "COMPLETED", "FAILED").contains(begun.checkout().getStatus())) {
                return CheckoutStateService.response(begun.checkout());
            }
            throw ServiceException.conflict("Checkout with this key is already processing; no duplicate downstream calls were made.");
        }
        var checkout = begun.checkout();
        List<Map<String, Object>> stockItems = calculation.lines().stream()
                .map(line -> Map.<String, Object>of("productId", line.productId(), "quantity", line.quantity())).toList();
        PeerServiceClient.Reservation reservation;
        try {
            reservation = peers.reserve(checkout.getId(), stockItems, idempotencyKey + ":inventory");
        } catch (ServiceException ex) {
            if (ex.getStatus().is4xxClientError()) state.rejectCheckout(checkout.getId());
            throw ex;
        }
        if (reservation.reservationId() == null) throw ServiceException.unavailable("M04 did not return a reservation identifier.");
        state.recordReservation(checkout.getId(), reservation.reservationId());

        List<Map<String, Object>> orderLines = calculation.lines().stream().map(line -> Map.<String, Object>of(
                "productId", line.productId(), "sku", Objects.requireNonNullElse(line.sku(), ""),
                "titleSnapshot", line.title(), "productType", line.productType(),
                "refurbishmentGrade", Objects.requireNonNullElse(line.refurbishmentGrade(), ""),
                "quantity", line.quantity(), "unitPrice", line.unitPrice(),
                "discountAmount", line.discountAmount(), "lineTotal", line.lineTotal())).toList();
        Map<String, String> address = Map.of("fullName", request.fullName(), "line1", request.addressLine1(),
                "line2", Objects.requireNonNullElse(request.addressLine2(), ""),
                "city", request.city(), "state", request.state(), "postalCode", request.postalCode(),
                "country", request.countryCode().toUpperCase(Locale.ROOT),
                "phone", Objects.requireNonNullElse(request.phone(), ""));
        PeerServiceClient.OrderCreated order;
        try {
            order = peers.createOrder(checkout.getId(), buyerId, reservation.reservationId(),
                    calculation.summary(), calculation.couponCode(), orderLines, address, idempotencyKey + ":order");
        } catch (ServiceException ex) {
            if (ex.getStatus().is4xxClientError()) {
                peers.releaseReservation(reservation.reservationId(), idempotencyKey + ":inventory-release");
                state.rejectCheckout(checkout.getId());
            }
            throw ex;
        }
        if (order.id() == null) throw ServiceException.unavailable("M06 did not return an order identifier.");
        state.recordOrder(checkout.getId(), order.id());

        PeerServiceClient.PaymentCreated payment;
        try {
            payment = peers.createPayment(checkout.getId(), order.id(),
                    calculation.summary().grandTotal(), currency, idempotencyKey + ":payment");
        } catch (ServiceException ex) {
            if (ex.getStatus().is4xxClientError()) {
                peers.releaseReservation(reservation.reservationId(), idempotencyKey + ":inventory-release");
                peers.cancelPendingOrder(order.id(), idempotencyKey + ":order-cancel");
                state.rejectCheckout(checkout.getId());
            }
            throw ex;
        }
        if (payment.paymentId() == null) throw ServiceException.unavailable("M07 did not return a payment intent identifier.");
        Instant expiry = payment.expiresAt() != null ? payment.expiresAt() : reservation.expiresAt();
        state.recordPayment(checkout.getId(), payment.paymentId(), payment.gatewayOrderRef(), expiry);
        return CheckoutStateService.response(state.existing(buyerId, idempotencyKey, fingerprint));
    }

    @Transactional(readOnly = true)
    CheckoutStateService.Calculation calculate(Cart cart, CheckoutRequest request) {
        List<CartItem> cartLines = cartItems.findByCartId(cart.getId());
        if (cartLines.isEmpty()) throw ServiceException.conflict("Cart is empty.");
        Instant now = Instant.now();
        List<WorkingLine> working = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal campaignDiscountTotal = BigDecimal.ZERO;
        for (CartItem item : cartLines) {
            PeerServiceClient.ProductSnapshot product = peers.getPublishedProduct(item.getProductId());
            var price = prices.findActive(item.getProductId(), now).stream().findFirst()
                    .orElseThrow(() -> ServiceException.invalid("An active retail price is unavailable for a cart item."));
            if (!currency.equals(price.getCurrency())) throw ServiceException.invalid("Cart contains an unsupported currency.");
            BigDecimal gross = price.getSellingPrice().multiply(BigDecimal.valueOf(item.getQuantity())).setScale(2, RoundingMode.HALF_UP);
            BigDecimal campaignUnitDiscount = promotions.findActiveCampaigns(now, item.getProductId()).stream()
                    .map(p -> PricingService.discount(price.getSellingPrice(), p.getDiscountType(), p.getDiscountValue()))
                    .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            BigDecimal campaignDiscount = campaignUnitDiscount.multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(gross);
            campaignDiscountTotal = campaignDiscountTotal.add(campaignDiscount);
            working.add(new WorkingLine(item.getProductId(), item.getQuantity(), price.getSellingPrice(),
                    gross, campaignDiscount, BigDecimal.ZERO, product));
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal couponDiscount = BigDecimal.ZERO;
        Promotion coupon = null;
        String couponCode = request.couponCode() == null || request.couponCode().isBlank()
                ? null : request.couponCode().trim().toUpperCase(Locale.ROOT);
        if (couponCode != null) {
            Promotion applyingCoupon = promotions.findByCodeIgnoreCase(couponCode)
                    .orElseThrow(() -> ServiceException.invalid("Coupon code is not valid."));
            coupon = applyingCoupon;
            if (!applyingCoupon.isActive() || !"COUPON".equals(applyingCoupon.getPromotionType())
                    || applyingCoupon.getStartsAt().isAfter(now) || (applyingCoupon.getEndsAt() != null && !applyingCoupon.getEndsAt().isAfter(now))) {
                throw ServiceException.invalid("Coupon code is not currently valid.");
            }
            BigDecimal eligibleAmount = working.stream()
                    .filter(line -> applyingCoupon.getProductId() == null || applyingCoupon.getProductId().equals(line.productId))
                    .map(line -> line.gross.subtract(line.campaignDiscount))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (eligibleAmount.signum() == 0) throw ServiceException.invalid("Coupon does not apply to any cart items.");
            couponDiscount = PricingService.discount(eligibleAmount, applyingCoupon.getDiscountType(), applyingCoupon.getDiscountValue());
            allocateCouponDiscount(working, applyingCoupon, couponDiscount);
        }
        Promotion selectedCoupon = coupon;
        BigDecimal discountTotal = campaignDiscountTotal.add(couponDiscount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxable = subtotal.subtract(discountTotal).max(BigDecimal.ZERO);
        BigDecimal tax = taxable.multiply(taxRatePercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal shipping = shippingFee.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).add(shipping).setScale(2, RoundingMode.HALF_UP);
        List<CheckoutStateService.CalculatedLine> lines = working.stream().map(line -> {
            BigDecimal discount = line.campaignDiscount.add(line.couponDiscount).setScale(2, RoundingMode.HALF_UP);
            BigDecimal net = line.gross.subtract(discount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            return new CheckoutStateService.CalculatedLine(line.productId, line.quantity, line.unitPrice, discount, net,
                    line.product.sku(), line.product.title(), line.product.productType(), line.product.refurbishmentGrade());
        }).toList();
        return new CheckoutStateService.Calculation(
                new CheckoutSummary(subtotal, discountTotal, tax, shipping, total, currency),
                couponCode, selectedCoupon == null ? null : selectedCoupon.getId(), lines);
    }

    private void allocateCouponDiscount(List<WorkingLine> lines, Promotion coupon, BigDecimal amount) {
        List<WorkingLine> eligible = lines.stream()
                .filter(line -> coupon.getProductId() == null || coupon.getProductId().equals(line.productId))
                .filter(line -> line.gross.compareTo(line.campaignDiscount) > 0).toList();
        BigDecimal base = eligible.stream().map(line -> line.gross.subtract(line.campaignDiscount))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < eligible.size(); i++) {
            WorkingLine line = eligible.get(i);
            BigDecimal lineBase = line.gross.subtract(line.campaignDiscount);
            BigDecimal portion = i == eligible.size() - 1
                    ? amount.subtract(allocated)
                    : amount.multiply(lineBase).divide(base, 2, RoundingMode.DOWN);
            portion = portion.min(lineBase);
            line.couponDiscount = portion;
            allocated = allocated.add(portion);
        }
    }

    private static final class WorkingLine {
        private final UUID productId;
        private final int quantity;
        private final BigDecimal unitPrice;
        private final BigDecimal gross;
        private final BigDecimal campaignDiscount;
        private BigDecimal couponDiscount;
        private final PeerServiceClient.ProductSnapshot product;
        private WorkingLine(UUID productId, int quantity, BigDecimal unitPrice, BigDecimal gross,
                            BigDecimal campaignDiscount, BigDecimal couponDiscount,
                            PeerServiceClient.ProductSnapshot product) {
            this.productId = productId; this.quantity = quantity; this.unitPrice = unitPrice;
            this.gross = gross; this.campaignDiscount = campaignDiscount; this.couponDiscount = couponDiscount;
            this.product = product;
        }
    }
}
