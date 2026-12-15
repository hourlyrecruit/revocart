package com.revocart.payment.dto.request;
import jakarta.validation.constraints.*; import java.math.BigDecimal; import java.util.UUID;
public record CreatePaymentIntentRequest(@NotNull UUID orderId,@NotNull UUID buyerId,@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal amount,@NotBlank @Pattern(regexp="INR") String currency) {}
