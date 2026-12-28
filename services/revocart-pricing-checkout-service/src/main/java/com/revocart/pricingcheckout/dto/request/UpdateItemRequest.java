package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a cart item quantity.")
public record UpdateItemRequest(
        @Schema(description = "New quantity.") Integer quantity) {
}
