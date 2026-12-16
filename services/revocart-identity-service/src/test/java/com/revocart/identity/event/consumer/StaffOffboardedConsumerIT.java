package com.revocart.identity.event.consumer;

import com.revocart.identity.event.EventEnvelope;
import com.revocart.identity.repository.RefreshSessionRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@org.springframework.context.annotation.Import(StaffOffboardedConsumerIT.KafkaTemplateSpyConfig.class)
class StaffOffboardedConsumerIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static ConfluentKafkaContainer kafka = new ConfluentKafkaContainer(org.testcontainers.utility.DockerImageName.parse("confluentinc/cp-kafka:7.7.1"))
            .withStartupTimeout(Duration.ofMinutes(2));

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private RefreshSessionRepository refreshSessionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String INPUT_TOPIC = "revocart.workforce.staff.v1";
    private static final String DLT_TOPIC = "revocart.identity.staff-offboarded.DLT";

    @Test
    void successfulProcessingDeactivatesAccount() throws Exception {
        UUID userId = UUID.randomUUID();
        insertUser(userId, "ACTIVE");

        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, userId.toString(), null, Map.of("userId", userId.toString()));
        kafkaTemplate.send(INPUT_TOPIC, userId.toString(), objectMapper.writeValueAsString(envelope)).get();

        await(() -> "DEACTIVATED".equals(accountStatus(userId)), Duration.ofSeconds(10));

        assertThat(accountStatus(userId)).isEqualTo("DEACTIVATED");
        assertThat(processedCount(envelope.eventId())).isEqualTo(1);
    }

    @Test
    void duplicateEventIsIdempotent() throws Exception {
        UUID userId = UUID.randomUUID();
        insertUser(userId, "ACTIVE");

        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, userId.toString(), null, Map.of("userId", userId.toString()));
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, userId.toString(), json).get();
        await(() -> "DEACTIVATED".equals(accountStatus(userId)), Duration.ofSeconds(10));

        kafkaTemplate.send(INPUT_TOPIC, userId.toString(), json).get();
        Thread.sleep(2000);

        assertThat(accountStatus(userId)).isEqualTo("DEACTIVATED");
        assertThat(processedCount(envelope.eventId())).isEqualTo(1);
    }

    @Test
    void invalidJsonRoutesToDeadLetterTopic() throws Exception {
        String invalidJson = "{not-json";
        kafkaTemplate.send(INPUT_TOPIC, "bad", invalidJson).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), invalidJson);
        assertThat(dltRecord).isNotNull();
        assertThat(dltRecord.value()).isEqualTo(invalidJson);
    }

    @Test
    void missingEventIdRoutesToDeadLetterTopic() throws Exception {
        EventEnvelope envelope = new EventEnvelope(
                null, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, UUID.randomUUID().toString(), null,
                Map.of("userId", UUID.randomUUID().toString()));
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, "missing-id", json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), json);
        assertThat(dltRecord).isNotNull();
    }

    @Test
    void unsupportedEventTypeRoutesToDeadLetterTopic() throws Exception {
        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), "UnsupportedEvent", "1.0", Instant.now(),
                "workforce", null, UUID.randomUUID().toString(), null, Map.of());
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, "unsupported", json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), json);
        assertThat(dltRecord).isNotNull();
    }

    @Test
    void missingUserIdRoutesToDeadLetterTopic() throws Exception {
        UUID eventId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, eventId.toString(), null, Map.of());
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, "missing-user", json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), json);
        assertThat(dltRecord).isNotNull();
        assertThat(processedCount(eventId)).isEqualTo(0);
    }

    @Test
    void malformedUserIdRoutesToDeadLetterTopic() throws Exception {
        UUID eventId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, eventId.toString(), null, Map.of("userId", "not-a-uuid"));
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, "bad-user", json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), json);
        assertThat(dltRecord).isNotNull();
        assertThat(processedCount(eventId)).isEqualTo(0);
    }

    @Test
    void invalidPayloadDoesNotCreateProcessedEventMarker() throws Exception {
        UUID eventId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, eventId.toString(), null, Map.of());
        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, "invalid-payload", json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(10), json);
        assertThat(dltRecord).isNotNull();
        assertThat(processedCount(eventId)).isEqualTo(0);
    }

    @Test
    void transientDatabaseFailureRetriesAndSucceeds() throws Exception {
        UUID userId = UUID.randomUUID();
        insertUser(userId, "ACTIVE");
        UUID eventId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, userId.toString(), null, Map.of("userId", userId.toString()));

        doThrow(new RuntimeException("database failure"))
                .doReturn(0)
                .when(refreshSessionRepository)
                .revokeAllForUser(any(UUID.class), any(Instant.class));

        kafkaTemplate.send(INPUT_TOPIC, userId.toString(), objectMapper.writeValueAsString(envelope)).get();
        await(() -> "DEACTIVATED".equals(accountStatus(userId)), Duration.ofSeconds(20));

        assertThat(accountStatus(userId)).isEqualTo("DEACTIVATED");
        assertThat(processedCount(eventId)).isEqualTo(1);
        reset(refreshSessionRepository);
    }

    @Test
    void databaseFailureRollsBackProcessedEventMarker() throws Exception {
        UUID userId = UUID.randomUUID();
        insertUser(userId, "ACTIVE");
        UUID eventId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "StaffOffboarded", "1.0", Instant.now(),
                "workforce", null, userId.toString(), null, Map.of("userId", userId.toString()));

        doThrow(new RuntimeException("database failure"))
                .when(refreshSessionRepository)
                .revokeAllForUser(any(UUID.class), any(Instant.class));

        String json = objectMapper.writeValueAsString(envelope);
        kafkaTemplate.send(INPUT_TOPIC, userId.toString(), json).get();

        ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(20), json);
        assertThat(dltRecord).isNotNull();
        assertThat(processedCount(eventId)).isEqualTo(0);
        reset(refreshSessionRepository);
    }

    @Test
    void dltPublishingRecoversAfterTemporaryFailure() throws Exception {
        String invalidJson = "{not-json-temporary";
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> {
            ProducerRecord<?, ?> record = invocation.getArgument(0);
            if (DLT_TOPIC.equals(record.topic()) && calls.incrementAndGet() == 1) {
                throw new RuntimeException("DLT publish failed");
            }
            return invocation.callRealMethod();
        }).when(kafkaTemplate).send(any(ProducerRecord.class));

        try {
            kafkaTemplate.send(INPUT_TOPIC, "bad-temporary", invalidJson).get();
            ConsumerRecord<String, String> dltRecord = pollDlt(Duration.ofSeconds(15), invalidJson);
            assertThat(dltRecord).isNotNull();
            assertThat(dltRecord.value()).isEqualTo(invalidJson);
        } finally {
            reset(kafkaTemplate);
        }
    }

    @Test
    void dltPublishingFailureDoesNotAcknowledgeOriginalMessage() throws Exception {
        String invalidJson = "{not-json-persistent";
        doAnswer(invocation -> {
            ProducerRecord<?, ?> record = invocation.getArgument(0);
            if (DLT_TOPIC.equals(record.topic())) {
                throw new RuntimeException("DLT publish failed");
            }
            return invocation.callRealMethod();
        }).when(kafkaTemplate).send(any(ProducerRecord.class));

        try {
            kafkaTemplate.send(INPUT_TOPIC, "bad-persistent", invalidJson).get();
            ConsumerRecord<String, String> duringFailure = pollDlt(Duration.ofSeconds(5), invalidJson);
            assertThat(duringFailure).isNull();

            reset(kafkaTemplate);
            ConsumerRecord<String, String> afterRecovery = pollDlt(Duration.ofSeconds(15), invalidJson);
            assertThat(afterRecovery).isNotNull();
            assertThat(afterRecovery.value()).isEqualTo(invalidJson);
        } finally {
            reset(kafkaTemplate);
        }
    }

    private void insertUser(UUID userId, String status) {
        jdbcTemplate.update(
                "INSERT INTO user_accounts (id, email, password_hash, full_name, account_status) VALUES (?, ?, ?, ?, ?)",
                userId, userId + "@example.com", "hash", "Test User", status);
    }

    private String accountStatus(UUID userId) {
        return jdbcTemplate.queryForObject(
                "SELECT account_status FROM user_accounts WHERE id = ?", String.class, userId);
    }

    private int processedCount(UUID eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM processed_events WHERE event_id = ?", Integer.class, eventId);
    }

    private ConsumerRecord<String, String> pollDlt(Duration timeout, String expectedValue) throws Exception {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(DLT_TOPIC));
            long deadline = System.currentTimeMillis() + timeout.toMillis();
            while (System.currentTimeMillis() < deadline) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
                if (!records.isEmpty()) {
                    for (ConsumerRecord<String, String> record : records) {
                        if (expectedValue == null || expectedValue.equals(record.value())) {
                            return record;
                        }
                    }
                }
            }
            return null;
        }
    }

    private void await(Check check, Duration timeout) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (check.ok()) {
                return;
            }
            Thread.sleep(200);
        }
    }

    @FunctionalInterface
    private interface Check {
        boolean ok();
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class KafkaTemplateSpyConfig {
        @org.springframework.context.annotation.Bean
        public org.springframework.beans.factory.config.BeanPostProcessor kafkaTemplateSpyPostProcessor() {
            return new org.springframework.beans.factory.config.BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof KafkaTemplate && "kafkaTemplate".equals(beanName)) {
                        return org.mockito.Mockito.spy((KafkaTemplate<?, ?>) bean);
                    }
                    return bean;
                }
            };
        }
    }
}
