package com.revocart.identity.service;

import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.UserProfileResponse;

import java.util.UUID;

public interface AdminIdentityService {

    UserProfileResponse createStaffUser(UUID adminId, CreateStaffUserRequest request);

    UserProfileResponse updateUserPermissions(UUID adminId, UUID targetUserId, UpdateUserPermissionsRequest request);

    UserProfileResponse updateUserStatus(UUID adminId, UUID targetUserId, UpdateUserStatusRequest request);

    void invalidateSuperAdminSessions(UUID adminId, String reason);
}
