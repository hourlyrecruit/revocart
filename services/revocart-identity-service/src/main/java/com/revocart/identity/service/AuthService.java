package com.revocart.identity.service;

import com.revocart.identity.dto.request.LoginRequest;
import com.revocart.identity.dto.request.LogoutRequest;
import com.revocart.identity.dto.request.OtpRequest;
import com.revocart.identity.dto.request.OtpVerifyRequest;
import com.revocart.identity.dto.request.RefreshTokenRequest;
import com.revocart.identity.dto.request.RegisterRequest;
import com.revocart.identity.dto.response.AuthTokenResponse;
import com.revocart.identity.dto.response.OtpRequestResponse;
import com.revocart.identity.dto.response.RegisterResponse;

import java.util.UUID;

public interface AuthService {

    RegisterResponse register(RegisterRequest request);

    OtpRequestResponse requestOtp(OtpRequest request);

    AuthTokenResponse verifyOtp(OtpVerifyRequest request);

    AuthTokenResponse login(LoginRequest request);

    AuthTokenResponse refresh(RefreshTokenRequest request);

    void logout(UUID userId, String accessTokenJti, java.time.Instant accessTokenExpiresAt, LogoutRequest request);
}
