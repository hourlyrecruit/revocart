package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.request.AddCartItemRequest;
import com.revocart.pricingcheckout.dto.request.UpdateCartItemRequest;
import com.revocart.pricingcheckout.dto.response.CartResponse;
import com.revocart.pricingcheckout.security.CallerIdentity;
import com.revocart.pricingcheckout.service.CartService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/carts/me")
@PreAuthorize("hasRole('BUYER')")
public class CartController {
    private final CartService carts;
    private final CallerIdentity callerIdentity;

    public CartController(CartService carts, CallerIdentity callerIdentity) {
        this.carts = carts; this.callerIdentity = callerIdentity;
    }

    @GetMapping
    public CartResponse getCart(Authentication authentication) {
        return carts.getCart(callerIdentity.userId(authentication));
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.OK)
    public CartResponse addItem(Authentication authentication, @Valid @RequestBody AddCartItemRequest request) {
        return carts.add(callerIdentity.userId(authentication), request);
    }

    @PutMapping("/items/{productId}")
    public CartResponse updateItem(Authentication authentication, @PathVariable UUID productId,
                                   @Valid @RequestBody UpdateCartItemRequest request) {
        return carts.update(callerIdentity.userId(authentication), productId, request.quantity());
    }

    @DeleteMapping("/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(Authentication authentication, @PathVariable UUID productId) {
        carts.delete(callerIdentity.userId(authentication), productId);
    }
}
