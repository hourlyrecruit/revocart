package com.revocart.identity.event.producer;

import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.entity.OutboxEvent;
import com.revocart.identity.entity.OutboxStatus;
import com.revocart.identity.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "revocart.identity.outbox", name = "relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final IdentityProperties properties;
    private final TransactionTemplate transactionTemplate;

    public OutboxRelayScheduler(OutboxEventRepository outboxEventRepository,
                                KafkaTemplate<String, String> kafkaTemplate) {
        this(outboxEventRepository, kafkaTemplate, new IdentityProperties(), null);
    }

    public OutboxRelayScheduler(OutboxEventRepository outboxEventRepository,
                                KafkaTemplate<String, String> kafkaTemplate,
                                IdentityProperties properties) {
        this(outboxEventRepository, kafkaTemplate, properties, null);
    }

    @Autowired
    public OutboxRelayScheduler(OutboxEventRepository outboxEventRepository,
                                KafkaTemplate<String, String> kafkaTemplate,
                                IdentityProperties properties,
                                PlatformTransactionManager transactionManager) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
        this.transactionTemplate = transactionManager == null ? null : new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${revocart.identity.outbox.poll-interval-ms:5000}")
    public void publishPendingEvents() {
        Instant now = Instant.now();
        List<OutboxEvent> claimed = claimDueEvents(now);

        for (OutboxEvent event : claimed) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload())
                        .get(3, TimeUnit.SECONDS);
                markPublished(event, Instant.now());
            } catch (Exception ex) {
                markFailedOrRetry(event, ex, Instant.now());
            }
        }
    }

    private List<OutboxEvent> claimDueEvents(Instant now) {
        Supplier<List<OutboxEvent>> action = () -> {
            List<OutboxEvent> due = outboxEventRepository.findDueEventsForUpdate(
                    OutboxStatus.PENDING.name(), now, batchSize());
            Instant claimUntil = now.plusMillis(claimTimeoutMs());
            for (OutboxEvent event : due) {
                event.setNextRetryAt(claimUntil);
            }
            outboxEventRepository.saveAll(due);
            outboxEventRepository.flush();
            return due;
        };

        if (transactionTemplate != null) {
            List<OutboxEvent> claimed = transactionTemplate.execute(status -> action.get());
            return claimed == null ? List.of() : claimed;
        }
        return action.get();
    }

    private void markPublished(OutboxEvent event, Instant now) {
        Runnable action = () -> {
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(now);
            event.setNextRetryAt(null);
            event.setLastError(null);
            outboxEventRepository.save(event);
        };
        runInTransaction(action);
    }

    private void markFailedOrRetry(OutboxEvent event, Exception ex, Instant now) {
        Runnable action = () -> {
            int attempts = event.getRetryCount() + 1;
            event.setRetryCount(attempts);
            event.setLastError(safeError(ex));

            if (attempts >= maxAttempts()) {
                event.setStatus(OutboxStatus.FAILED);
                event.setFailedAt(now);
                event.setNextRetryAt(null);
                log.error("Outbox event permanently failed after {} attempts: id={} type={}",
                        attempts, event.getId(), event.getEventType());
            } else {
                event.setStatus(OutboxStatus.PENDING);
                event.setFailedAt(null);
                event.setNextRetryAt(now.plus(calculateNextRetryDelay(attempts)));
                log.warn("Outbox event delivery attempt {} failed: id={} type={}",
                        attempts, event.getId(), event.getEventType());
            }
            outboxEventRepository.save(event);
        };
        runInTransaction(action);
    }

    private void runInTransaction(Runnable action) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }

    public Duration calculateNextRetryDelay(int retryCount) {
        int attempts = Math.max(1, retryCount);
        long delayMs = initialRetryDelayMs();
        int exponent = attempts - 1;
        for (int i = 0; i < exponent && delayMs < maxRetryDelayMs(); i++) {
            delayMs = (long) Math.min((double) delayMs * backoffMultiplier(),
                    (double) maxRetryDelayMs());
        }
        delayMs = Math.min(delayMs, maxRetryDelayMs());

        long jitterMs = 0L;
        double jitter = retryJitter();
        if (jitter > 0.0) {
            jitterMs = (long) (delayMs * jitter * ThreadLocalRandom.current().nextDouble());
        }
        return Duration.ofMillis(delayMs + jitterMs);
    }

    private int batchSize() {
        return Math.max(1, properties.getOutbox().getBatchSize());
    }

    private long initialRetryDelayMs() {
        return Math.max(1000L, properties.getOutbox().getInitialRetryDelayMs());
    }

    private double backoffMultiplier() {
        return Math.max(1.0, properties.getOutbox().getBackoffMultiplier());
    }

    private long maxRetryDelayMs() {
        return Math.max(initialRetryDelayMs(), properties.getOutbox().getMaxRetryDelayMs());
    }

    private double retryJitter() {
        return Math.max(0.0, Math.min(1.0, properties.getOutbox().getRetryJitter()));
    }

    private int maxAttempts() {
        return Math.max(1, properties.getOutbox().getMaxAttempts());
    }

    private long claimTimeoutMs() {
        return Math.max(1000L, properties.getOutbox().getClaimTimeoutMs());
    }

    private String safeError(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getClass().getSimpleName() + ": "
                + (root.getMessage() == null ? "" : root.getMessage());
        message = message.replaceAll("\\s+", " ").trim();
        if (message.length() > 1000) {
            message = message.substring(0, 1000);
        }
        return message;
    }
}
