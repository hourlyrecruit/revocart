package com.revocart.payment.dto.request;
import jakarta.validation.constraints.*; import java.math.BigDecimal;
public record CreateRefundRequest(@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal amount,@NotBlank @Size(max=500) String reason) {}
