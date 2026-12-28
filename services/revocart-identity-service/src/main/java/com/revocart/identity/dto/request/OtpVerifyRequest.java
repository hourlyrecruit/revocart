package com.revocart.identity.dto.request;

import com.revocart.identity.entity.OtpPurpose;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Request to verify a one-time password (OTP).")
public record OtpVerifyRequest(
        @Schema(description = "Email address or phone number that received the OTP.")
        @NotBlank(message = "Target email or phone is required")
        String target,

        @Schema(description = "Purpose of the OTP.")
        @NotNull(message = "Purpose is required")
        OtpPurpose purpose,

        @Schema(description = "6-digit OTP code.")
        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^\\d{6}$", message = "OTP must be a 6-digit code")
        String otpCode,

        @Schema(description = "Optional device information.") String deviceInfo
) {
}
