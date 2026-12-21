package com.revocart.operations.storage;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3StorageServiceTest {

    @Test
    void storeCallsPutObject() throws Exception {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(client, "bucket");

        service.store("key.jpg", new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(captor.capture(), any(software.amazon.awssdk.core.sync.RequestBody.class));
        assertThat(captor.getValue().bucket()).isEqualTo("bucket");
        assertThat(captor.getValue().key()).isEqualTo("key.jpg");
    }

    @Test
    void existsReturnsTrueWhenHeadSucceeds() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(client, "bucket");

        service.exists("key.jpg");

        verify(client).headObject(any(HeadObjectRequest.class));
    }

    @Test
    void deleteCallsDeleteObject() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(client, "bucket");

        service.delete("key.jpg");

        verify(client).deleteObject(any(DeleteObjectRequest.class));
    }
}
