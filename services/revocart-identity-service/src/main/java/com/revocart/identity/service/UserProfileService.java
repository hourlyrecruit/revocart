package com.revocart.identity.service;

import com.revocart.identity.dto.request.UpdateProfileRequest;
import com.revocart.identity.dto.response.UserProfileResponse;

import java.util.UUID;

public interface UserProfileService {

    UserProfileResponse getProfile(UUID userId);

    UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request);
}
