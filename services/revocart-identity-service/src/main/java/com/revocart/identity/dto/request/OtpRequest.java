package com.revocart.identity.dto.request;

import com.revocart.identity.entity.OtpChannel;
import com.revocart.identity.entity.OtpPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OtpRequest(
        @NotBlank(message = "Target email or phone is required")
        String target,

        @NotNull(message = "Channel is required")
        OtpChannel channel,

        @NotNull(message = "Purpose is required")
        OtpPurpose purpose
) {
}
