package com.revocart.identity.bootstrap;

import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.service.PermissionGroupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class PermissionCatalogueSyncRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PermissionCatalogueSyncRunner.class);

    private final PermissionGroupService permissionGroupService;
    private final UserAccountRepository userAccountRepository;
    private final TokenRevocationService tokenRevocationService;

    public PermissionCatalogueSyncRunner(PermissionGroupService permissionGroupService,
                                        UserAccountRepository userAccountRepository,
                                        TokenRevocationService tokenRevocationService) {
        this.permissionGroupService = permissionGroupService;
        this.userAccountRepository = userAccountRepository;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean changed = permissionGroupService.ensureSuperAdminGroup();
        if (!changed) {
            return;
        }
        for (UUID userId : permissionGroupService.findSuperAdminUserIds()) {
            userAccountRepository.findById(userId).ifPresent(user -> {
                user.setTokenVersion(user.getTokenVersion() + 1);
                userAccountRepository.save(user);
                if (tokenRevocationService != null) {
                    tokenRevocationService.publishTokenVersion(userId, user.getTokenVersion());
                }
                permissionGroupService.invalidateEffectivePermissions(userId);
            });
        }
        log.info("Permission catalogue changed; SUPER_ADMIN token versions incremented.");
    }
}