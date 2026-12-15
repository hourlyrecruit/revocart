package com.revocart.identity.mapper;

import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserPermission;
import com.revocart.identity.entity.UserRole;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class IdentityMapper {

    public UserProfileResponse toUserProfileResponse(UserAccount user,
                                                     List<UserRole> roles,
                                                     List<UserPermission> permissions) {
        List<String> roleCodes = roles.stream()
                .map(ur -> ur.getRole().getCode().name())
                .sorted()
                .toList();

        List<UserProfileResponse.PermissionGrantResponse> permResponses = permissions.stream()
                .map(up -> new UserProfileResponse.PermissionGrantResponse(
                        up.getPermission().getCode(),
                        up.getLocationScope()))
                .toList();

        return new UserProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getAccountStatus(),
                user.isInternalStaff(),
                roleCodes,
                permResponses,
                user.getCreatedAt()
        );
    }
}
