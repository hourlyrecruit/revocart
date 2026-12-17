package com.revocart.supportnotification.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.listener.ConsumerAwareRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.util.backoff.BackOff;

import java.time.Duration;

@Configuration
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    private final SupportNotificationProperties properties;

    public KafkaConsumerConfig(SupportNotificationProperties properties) {
        this.properties = properties;
    }

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<String, String> kafkaTemplate) {
        SupportNotificationProperties.Kafka kafka = properties.getKafka();
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(kafka.getDltTopic(), -1));
        recoverer.setAppendOriginalHeaders(true);
        recoverer.setRetainExceptionHeader(true);
        recoverer.setFailIfSendResultIsError(true);
        recoverer.setWaitForSendResultTimeout(Duration.ofMillis(kafka.getDltPublishTimeoutMs()));
        return recoverer;
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(DeadLetterPublishingRecoverer deadLetterPublishingRecoverer) {
        SupportNotificationProperties.Kafka kafka = properties.getKafka();
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(kafka.getRetryMaxAttempts());
        backOff.setInitialInterval(kafka.getRetryInitialIntervalMs());
        backOff.setMultiplier(kafka.getRetryMultiplier());
        backOff.setMaxInterval(kafka.getRetryMaxIntervalMs());
        backOff.setJitter(kafka.getRetryJitterMs());

        ConsumerAwareRecordRecoverer loggingRecoverer = (ConsumerRecord<?, ?> record, Consumer<?, ?> consumer,
                Exception exception) -> {
            try {
                deadLetterPublishingRecoverer.accept(record, consumer, exception);
                log.info("Published failed record to DLT topic={} partition={} offset={} exception={}",
                        kafka.getDltTopic(), record.partition(), record.offset(), exception.getClass().getName());
            } catch (RuntimeException recoveryException) {
                log.error("Failed to publish record to DLT topic={} partition={} offset={} exception={}",
                        kafka.getDltTopic(), record.partition(), record.offset(), exception.getClass().getName(),
                        recoveryException);
                throw recoveryException;
            }
        };

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(loggingRecoverer, backOff);
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class,
                tools.jackson.core.JacksonException.class);
        errorHandler.setAckAfterHandle(true);
        errorHandler.setResetStateOnRecoveryFailure(false);
        return errorHandler;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler kafkaErrorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        factory.setConcurrency(properties.getKafka().getConsumerConcurrency());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}