package com.revocart.identity.service;

import com.revocart.identity.dto.request.MfaDisableRequest;
import com.revocart.identity.dto.request.MfaVerifyRequest;
import com.revocart.identity.dto.request.PasswordResetConfirmRequest;
import com.revocart.identity.dto.request.PasswordResetRequest;
import com.revocart.identity.dto.request.RecoveryCodeUseRequest;
import com.revocart.identity.dto.response.MfaSetupResponse;

import java.util.UUID;

public interface MfaManagementService {

    MfaSetupResponse setupMfa(UUID userId);

    void verifyMfa(UUID userId, MfaVerifyRequest request);

    void disableMfa(UUID userId, MfaDisableRequest request);

    void useRecoveryCode(UUID userId, RecoveryCodeUseRequest request);

    com.revocart.identity.dto.response.OtpRequestResponse requestPasswordReset(PasswordResetRequest request);

    void confirmPasswordReset(PasswordResetConfirmRequest request);

    void adminUnlock(UUID targetUserId);
}