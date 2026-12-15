package com.revocart.orderfulfillment.dto.request;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record CreateReturnRequest(
    @Pattern(regexp="RETURN|EXCHANGE") @NotBlank String type,
    @NotBlank @Size(max=1000) String reason,
    @NotEmpty List<@Valid ReturnItemRequest> items
) {}
