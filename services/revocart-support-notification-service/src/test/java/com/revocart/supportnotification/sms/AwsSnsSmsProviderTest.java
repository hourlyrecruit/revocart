package com.revocart.supportnotification.sms;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;
import software.amazon.awssdk.services.sns.model.SnsException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AwsSnsSmsProviderTest {

    @Test
    void sendsNormalizedIndianNumberOnSuccess() {
        SnsClient client = mock(SnsClient.class);
        when(client.publish(any(PublishRequest.class))).thenReturn(PublishResponse.builder().messageId("m1").build());
        AwsSnsSmsProvider provider = new AwsSnsSmsProvider(true, "ap-south-1", "Transactional", "RevoCart", client);
        provider.send("9876543210", "hello");
        org.mockito.ArgumentCaptor<PublishRequest> captor = org.mockito.ArgumentCaptor.forClass(PublishRequest.class);
        verify(client).publish(captor.capture());
        PublishRequest captured = captor.getValue();
        assertThat(captured.phoneNumber()).isEqualTo("+919876543210");
        assertThat(captured.messageAttributes().get("AWS.SNS.SMS.SMSType").stringValue()).isEqualTo("Transactional");
        assertThat(captured.messageAttributes().get("AWS.SNS.SMS.SenderID").stringValue()).isEqualTo("RevoCart");
    }

    @Test
    void keepsE164Number() {
        SnsClient client = mock(SnsClient.class);
        when(client.publish(any(PublishRequest.class))).thenReturn(PublishResponse.builder().messageId("m2").build());
        AwsSnsSmsProvider provider = new AwsSnsSmsProvider(true, "ap-south-1", "Transactional", "RevoCart", client);
        provider.send("+919876543210", "hello");
        org.mockito.ArgumentCaptor<PublishRequest> captor = org.mockito.ArgumentCaptor.forClass(PublishRequest.class);
        verify(client).publish(captor.capture());
        assertThat(captor.getValue().phoneNumber()).isEqualTo("+919876543210");
    }

    @Test
    void throwsOnSnsFailure() {
        SnsClient client = mock(SnsClient.class);
        when(client.publish(any(PublishRequest.class))).thenThrow(SnsException.builder().message("boom").build());
        AwsSnsSmsProvider provider = new AwsSnsSmsProvider(true, "ap-south-1", "Transactional", "RevoCart", client);
        assertThatThrownBy(() -> provider.send("9876543210", "hello")).isInstanceOf(SnsException.class);
    }

    @Test
    void disabledProviderThrows() {
        AwsSnsSmsProvider provider = new AwsSnsSmsProvider(false, "", "Transactional", "RevoCart", null);
        assertThatThrownBy(() -> provider.send("9876543210", "hello")).isInstanceOf(IllegalStateException.class);
        assertThat(provider.isEnabled()).isFalse();
    }

    @Test
    void missingRegionDisablesProvider() {
        AwsSnsSmsProvider provider = new AwsSnsSmsProvider(true, "", "Transactional", "RevoCart", null);
        assertThat(provider.isEnabled()).isFalse();
    }
}