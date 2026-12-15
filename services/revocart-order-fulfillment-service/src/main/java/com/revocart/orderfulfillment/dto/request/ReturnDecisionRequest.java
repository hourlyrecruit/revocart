package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.constraints.*;
public record ReturnDecisionRequest(
    @Pattern(regexp="APPROVE|REJECT") @NotBlank String decision,
    @Size(max=1000) String reason
) {}
