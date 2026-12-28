package com.revocart.identity.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "revocart.identity.revoked-jti", name = "cleanup-enabled",
        havingValue = "true", matchIfMissing = true)
public class RevokedTokenCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(RevokedTokenCleanupScheduler.class);

    private final TokenRevocationService tokenRevocationService;

    @Value("${revocart.identity.revoked-jti.cleanup-batch-size:500}")
    private int batchSize;

    @Value("${revocart.identity.revoked-jti.cleanup-max-batches:10}")
    private int maxBatches;

    public RevokedTokenCleanupScheduler(TokenRevocationService tokenRevocationService) {
        this.tokenRevocationService = tokenRevocationService;
    }

    @Scheduled(fixedDelayString = "${revocart.identity.revoked-jti.cleanup-interval-ms:3600000}")
    public void purgeExpired() {
        try {
            int deleted = tokenRevocationService.purgeExpiredRevokedJtis(batchSize, maxBatches);
            if (deleted > 0) {
                log.info("Purged {} expired revoked access-token JTIs", deleted);
            }
        } catch (RuntimeException ex) {
            log.warn("Revoked access-token cleanup failed", ex);
        }
    }
}