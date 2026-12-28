package com.revocart.supportnotification.sms;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;
import software.amazon.awssdk.services.sns.model.SnsException;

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
        verify(client).publish(any(PublishRequest.class));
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
    }
}