package com.revocart.supportnotification.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.SnsException;

import java.util.HashMap;
import java.util.Map;

@Component
public class AwsSnsSmsProvider implements SmsProvider {

    private static final Logger log = LoggerFactory.getLogger(AwsSnsSmsProvider.class);

    private final boolean enabled;
    private final String smsType;
    private final String senderId;
    private final SnsClient snsClient;

    @Autowired
    public AwsSnsSmsProvider(
            @Value("${revocart.sns.enabled:false}") boolean enabled,
            @Value("${revocart.sns.region:}") String region,
            @Value("${revocart.sns.sms-type:Transactional}") String smsType,
            @Value("${revocart.sns.sender-id:RevoCart}") String senderId) {
        this(enabled, region, smsType, senderId, null);
    }

    AwsSnsSmsProvider(boolean enabled, String region, String smsType, String senderId, SnsClient client) {
        this.enabled = enabled && region != null && !region.isBlank();
        this.smsType = smsType == null || smsType.isBlank() ? "Transactional" : smsType;
        this.senderId = senderId;
        if (client != null) {
            this.snsClient = client;
        } else {
            this.snsClient = this.enabled
                    ? SnsClient.builder().region(Region.of(region)).build()
                    : null;
        }
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    private String normalize(String phoneNumber) {
        if (phoneNumber == null) {
            return null;
        }
        String trimmed = phoneNumber.trim();
        if (trimmed.startsWith("+")) {
            return trimmed;
        }
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            return "+91" + digits;
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return "+" + digits;
        }
        return trimmed;
    }

    @Override
    public void send(String phoneNumber, String message) {
        if (!enabled) {
            throw new IllegalStateException("AWS SNS SMS is not enabled.");
        }
        String target = normalize(phoneNumber);
        Map<String, MessageAttributeValue> attributes = new HashMap<>();
        if (senderId != null && !senderId.isBlank()) {
            attributes.put("AWS.SNS.SMS.SenderID", MessageAttributeValue.builder()
                    .dataType("String").stringValue(senderId).build());
        }
        attributes.put("AWS.SNS.SMS.SMSType", MessageAttributeValue.builder()
                .dataType("String").stringValue(smsType).build());
        try {
            snsClient.publish(PublishRequest.builder()
                    .phoneNumber(target)
                    .message(message)
                    .messageAttributes(attributes)
                    .build());
            log.info("SMS sent to {}", target);
        } catch (SnsException ex) {
            log.warn("SMS delivery failed for {}: {}", target, ex.awsErrorDetails() == null
                    ? ex.getClass().getSimpleName() : ex.awsErrorDetails().errorCode());
            throw ex;
        }
    }
}