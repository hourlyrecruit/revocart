package com.revocart.identity.service;

import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.response.OtpRequestResponse;

import java.util.UUID;

public interface AccountSecurityService {

    OtpRequestResponse requestPasswordReset(PasswordResetRequest request);

    void confirmPasswordReset(PasswordResetConfirmRequest request);

    void adminUnlock(UUID targetUserId);
}
