package com.revocart.identity.service.impl;

import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.mapper.IdentityMapper;
import com.revocart.identity.dto.request.UpdateProfileRequest;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.service.UserProfileService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserProfileServiceImpl implements UserProfileService {

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final IdentityMapper identityMapper;

    public UserProfileServiceImpl(UserAccountRepository userAccountRepository,
                                  UserRoleRepository userRoleRepository,
                                  UserPermissionRepository userPermissionRepository,
                                  IdentityMapper identityMapper) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.identityMapper = identityMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_USER_NOT_FOUND",
                        "User account not found."));

        return identityMapper.toUserProfileResponse(
                user,
                userRoleRepository.findByUserIdWithRole(userId),
                userPermissionRepository.findByUserIdWithPermission(userId)
        );
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_USER_NOT_FOUND",
                        "User account not found."));

        String normalizedPhone = request.phone() == null || request.phone().isBlank()
                ? null
                : request.phone().trim();
        if (normalizedPhone != null && !normalizedPhone.equals(user.getPhone())
                && userAccountRepository.existsByPhone(normalizedPhone)) {
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_DUPLICATE_EMAIL_OR_PHONE",
                    "An account with this phone number already exists.");
        }
        if (normalizedPhone == null && user.getEmail() == null) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Phone number is required when no email is registered.");
        }

        user.setFullName(request.fullName().trim());
        user.setPhone(normalizedPhone);
        userAccountRepository.save(user);

        return identityMapper.toUserProfileResponse(
                user,
                userRoleRepository.findByUserIdWithRole(userId),
                userPermissionRepository.findByUserIdWithPermission(userId)
        );
    }
}
