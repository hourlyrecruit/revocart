package com.revocart.identity.dto.request;

import com.revocart.identity.entity.OtpChannel;
import com.revocart.identity.entity.OtpPurpose;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Request to send a one-time password (OTP).")
public record OtpRequest(
        @Schema(description = "Email address or phone number that receives the OTP.")
        @NotBlank(message = "Target email or phone is required")
        String target,

        @Schema(description = "Delivery channel for the OTP.")
        @NotNull(message = "Channel is required")
        OtpChannel channel,

        @Schema(description = "Purpose of the OTP.")
        @NotNull(message = "Purpose is required")
        OtpPurpose purpose
) {
}
