package com.revocart.payment.dto.request;
import jakarta.validation.constraints.*; import java.math.BigDecimal; import java.util.UUID;
public record CreatePartnerPayoutRequest(@NotNull UUID partnerId,@NotNull UUID poId,@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal totalAmount,@NotBlank @Pattern(regexp="INR") String currency) {}
