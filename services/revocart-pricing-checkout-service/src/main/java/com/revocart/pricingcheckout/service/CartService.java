package com.revocart.pricingcheckout.service;

import com.revocart.pricingcheckout.client.PeerServiceClient;
import com.revocart.pricingcheckout.dto.request.AddCartItemRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.entity.Cart;
import com.revocart.pricingcheckout.entity.CartItem;
import com.revocart.pricingcheckout.exception.ServiceException;
import com.revocart.pricingcheckout.repository.CartItemRepository;
import com.revocart.pricingcheckout.repository.CartRepository;
import com.revocart.pricingcheckout.repository.RetailPriceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class CartService {
    private final CartRepository carts;
    private final CartItemRepository items;
    private final RetailPriceRepository prices;
    private final PeerServiceClient peers;
    private final String currency;

    public CartService(CartRepository carts, CartItemRepository items, RetailPriceRepository prices,
                       PeerServiceClient peers, @Value("${revocart.pricing.currency:INR}") String currency) {
        this.carts = carts; this.items = items; this.prices = prices; this.peers = peers; this.currency = currency;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(UUID buyerId) {
        Cart cart = carts.findByBuyerIdAndStatus(buyerId, "ACTIVE").orElse(null);
        if (cart == null) return new CartResponse(null, currency, List.of(), BigDecimal.ZERO.setScale(2));
        return response(cart);
    }

    @Transactional
    public CartResponse add(UUID buyerId, AddCartItemRequest request) {
        peers.getPublishedProduct(request.productId());
        Cart cart = carts.findByBuyerIdAndStatus(buyerId, "ACTIVE")
                .map(found -> carts.lockOwnedActive(found.getId(), buyerId).orElseThrow())
                .orElseGet(() -> carts.save(new Cart(buyerId)));
        CartItem item = items.findByCartIdAndProductId(cart.getId(), request.productId()).orElse(null);
        if (item == null) items.save(new CartItem(cart.getId(), request.productId(), request.quantity()));
        else {
            int quantity = item.getQuantity() + request.quantity();
            if (quantity > 99) throw ServiceException.invalid("Cart quantity cannot exceed 99 per product.");
            item.setQuantity(quantity);
        }
        return response(cart);
    }

    @Transactional
    public CartResponse update(UUID buyerId, UUID productId, int quantity) {
        Cart cart = activeCart(buyerId);
        CartItem item = items.findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> ServiceException.notFound("Cart item was not found."));
        item.setQuantity(quantity);
        return response(cart);
    }

    @Transactional
    public void delete(UUID buyerId, UUID productId) {
        Cart cart = activeCart(buyerId);
        CartItem item = items.findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> ServiceException.notFound("Cart item was not found."));
        items.delete(item);
    }

    @Transactional(readOnly = true)
    public Cart ownedActiveCart(UUID buyerId) {
        return carts.findByBuyerIdAndStatus(buyerId, "ACTIVE")
                .orElseThrow(() -> ServiceException.conflict("Cart is empty."));
    }

    private Cart activeCart(UUID buyerId) {
        return carts.findByBuyerIdAndStatus(buyerId, "ACTIVE")
                .flatMap(found -> carts.lockOwnedActive(found.getId(), buyerId))
                .orElseThrow(() -> ServiceException.notFound("Active cart was not found."));
    }

    private CartResponse response(Cart cart) {
        List<CartResponse.CartLine> lines = items.findByCartId(cart.getId()).stream().map(item -> {
            var price = prices.findActive(item.getProductId(), Instant.now()).stream().findFirst()
                    .orElseThrow(() -> ServiceException.notFound("An active price is unavailable for a cart item."));
            if (!currency.equals(price.getCurrency())) throw ServiceException.invalid("Cart contains an unsupported currency.");
            BigDecimal lineTotal = price.getSellingPrice().multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            return new CartResponse.CartLine(item.getProductId(), item.getQuantity(),
                    price.getSellingPrice(), lineTotal, "NOT_CHECKED");
        }).toList();
        BigDecimal subtotal = lines.stream().map(CartResponse.CartLine::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new CartResponse(cart.getId(), currency, lines, subtotal);
    }
}
