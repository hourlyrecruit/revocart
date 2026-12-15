package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.constraints.*;
import java.util.UUID;
public record ReturnItemRequest(@NotNull UUID orderItemId, @Min(1) int quantity) {}
