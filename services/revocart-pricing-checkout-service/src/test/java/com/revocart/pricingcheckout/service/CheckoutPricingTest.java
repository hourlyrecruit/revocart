package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.PeerServiceClient;
import com.revocart.pricingcheckout.dto.request.CheckoutRequest;
import com.revocart.pricingcheckout.entity.Cart;
import com.revocart.pricingcheckout.entity.CartItem;
import com.revocart.pricingcheckout.entity.Promotion;
import com.revocart.pricingcheckout.entity.RetailPrice;
import com.revocart.pricingcheckout.repository.CartItemRepository;
import com.revocart.pricingcheckout.repository.PromotionRepository;
import com.revocart.pricingcheckout.repository.RetailPriceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CheckoutPricingTest {
    @Mock private CartService cartService;
    @Mock private CartItemRepository cartItems;
    @Mock private RetailPriceRepository prices;
    @Mock private PromotionRepository promotions;
    @Mock private CheckoutStateService state;
    @Mock private PeerServiceClient peers;

    @Test
    void appliesCampaignCouponTaxAndShippingUsingServerPrices() {
        UUID productId = UUID.randomUUID();
        Cart cart = new Cart(UUID.randomUUID());
        when(cartItems.findByCartId(any())).thenReturn(List.of(new CartItem(null, productId, 1)));
        when(peers.getPublishedProduct(productId)).thenReturn(new PeerServiceClient.ProductSnapshot(
                productId, "SKU-1", "Test product", "NEW", null, "PUBLISHED"));
        when(prices.findActive(eq(productId), any())).thenReturn(List.of(new RetailPrice(productId, bd("12000"),
                bd("10000"), "INR", Instant.now().minusSeconds(10))));
        Promotion campaign = promotion("campaign", "PERCENTAGE", "10", null);
        Promotion coupon = promotion("SAVE500", "FIXED", "500", null);
        when(promotions.findActiveCampaigns(any(), eq(productId))).thenReturn(List.of(campaign));
        when(promotions.findByCodeIgnoreCase("SAVE500")).thenReturn(Optional.of(coupon));

        CheckoutService service = new CheckoutService(cartService, cartItems, prices, promotions, state, peers,
                "INR", bd("18"), bd("50"));
        var result = service.calculate(cart, request("SAVE500"));

        assertThat(result.summary().subtotal()).isEqualByComparingTo("10000.00");
        assertThat(result.summary().discountTotal()).isEqualByComparingTo("1500.00");
        assertThat(result.summary().taxTotal()).isEqualByComparingTo("1530.00");
        assertThat(result.summary().shippingFee()).isEqualByComparingTo("50.00");
        assertThat(result.summary().grandTotal()).isEqualByComparingTo("10080.00");
        assertThat(result.lines()).singleElement().satisfies(line -> {
            assertThat(line.unitPrice()).isEqualByComparingTo("10000");
            assertThat(line.discountAmount()).isEqualByComparingTo("1500.00");
            assertThat(line.lineTotal()).isEqualByComparingTo("8500.00");
        });
    }

    @Test
    void capsFixedDiscountAtEligibleSubtotalAndNeverReturnsNegativeTotals() {
        assertThat(PricingService.discount(bd("40.00"), "FIXED", bd("100.00")))
                .isEqualByComparingTo("40.00");
    }

    private static Promotion promotion(String code, String discountType, String value, UUID productId) {
        return new Promotion(code, code, "COUPON", discountType, bd(value), productId,
                10, 1, Instant.now().minusSeconds(60), null, null, null);
    }

    private static CheckoutRequest request(String coupon) {
        return new CheckoutRequest(coupon, "Buyer", "123 Main", null, "Pune", "MH", "411001", "IN", null);
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
