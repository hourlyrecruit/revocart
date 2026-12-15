package com.revocart.identity.dto.request;

import com.revocart.identity.entity.OtpPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpVerifyRequest(
        @NotBlank(message = "Target email or phone is required")
        String target,

        @NotNull(message = "Purpose is required")
        OtpPurpose purpose,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^\\d{6}$", message = "OTP must be a 6-digit code")
        String otpCode,

        String deviceInfo
) {
}
