package com.revocart.operations.storage;

import com.revocart.operations.config.ObjectStorageProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3StorageServiceTest {

    private static final String PUBLIC_BUCKET = "revocart-public";
    private static final String PRIVATE_BUCKET = "revocart-private";

    private static S3StorageService service(S3Client client) {
        return new S3StorageService(client, PUBLIC_BUCKET, PRIVATE_BUCKET, null, false);
    }

    @Test
    void publicUploadSelectsPublicBucket() throws Exception {
        S3Client client = mock(S3Client.class);
        S3StorageService service = service(client);

        service.store(StorageVisibility.PUBLIC, "catalogue/photo.jpg",
                new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().bucket()).isEqualTo(PUBLIC_BUCKET);
        assertThat(captor.getValue().key()).isEqualTo("catalogue/photo.jpg");
    }

    @Test
    void privateUploadSelectsPrivateBucket() throws Exception {
        S3Client client = mock(S3Client.class);
        S3StorageService service = service(client);

        service.store(StorageVisibility.PRIVATE, "acquisition/photo.jpg",
                new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().bucket()).isEqualTo(PRIVATE_BUCKET);
    }

    @Test
    void loadUsesBucketForVisibilityAndStoredBucket() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = service(client);

        service.load(StorageVisibility.PUBLIC, "catalogue/photo.jpg", null);

        ArgumentCaptor<HeadObjectRequest> captor = ArgumentCaptor.forClass(HeadObjectRequest.class);
        verify(client).headObject(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo(PUBLIC_BUCKET);

        S3Client legacyClient = mock(S3Client.class);
        S3StorageService legacyService = new S3StorageService(
                legacyClient, PUBLIC_BUCKET, PRIVATE_BUCKET, "revocart-legacy", false);
        legacyService.load(StorageVisibility.PRIVATE, "acquisition/photo.jpg", "revocart-old-bucket");

        ArgumentCaptor<HeadObjectRequest> legacyCaptor = ArgumentCaptor.forClass(HeadObjectRequest.class);
        verify(legacyClient).headObject(legacyCaptor.capture());
        assertThat(legacyCaptor.getValue().bucket()).isEqualTo("revocart-old-bucket");
    }

    @Test
    void loadUsesLegacyBucketWhenStoredBucketIsNull() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(
                client, PUBLIC_BUCKET, PRIVATE_BUCKET, "revocart-legacy", false);

        service.load(StorageVisibility.PRIVATE, "old/key.jpg", null);

        ArgumentCaptor<HeadObjectRequest> captor = ArgumentCaptor.forClass(HeadObjectRequest.class);
        verify(client).headObject(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo("revocart-legacy");
    }

    @Test
    void deleteUsesCorrectBucket() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = service(client);

        service.delete(StorageVisibility.PUBLIC, "catalogue/photo.jpg", null);
        service.delete(StorageVisibility.PRIVATE, "acquisition/photo.jpg", PRIVATE_BUCKET);

        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(client, times(2)).deleteObject(captor.capture());
        List<DeleteObjectRequest> requests = captor.getAllValues();
        assertThat(requests.get(0).bucket()).isEqualTo(PUBLIC_BUCKET);
        assertThat(requests.get(0).key()).isEqualTo("catalogue/photo.jpg");
        assertThat(requests.get(1).bucket()).isEqualTo(PRIVATE_BUCKET);
        assertThat(requests.get(1).key()).isEqualTo("acquisition/photo.jpg");
    }

    @Test
    void existsUsesStoredBucketWhenPresent() {
        S3Client client = mock(S3Client.class);
        S3StorageService service = service(client);

        service.exists(StorageVisibility.PUBLIC, "catalogue/photo.jpg", "explicit-bucket");

        ArgumentCaptor<HeadObjectRequest> captor = ArgumentCaptor.forClass(HeadObjectRequest.class);
        verify(client).headObject(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo("explicit-bucket");
    }

    @Test
    void createBucketIfMissingCreatesBothBucketsAndPublicReadPolicy() throws Exception {
        S3Client client = mock(S3Client.class);
        when(client.headBucket(any(HeadBucketRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("missing").build());
        S3StorageService service = new S3StorageService(client, PUBLIC_BUCKET, PRIVATE_BUCKET, null, true);

        service.store(StorageVisibility.PUBLIC, "catalogue/photo.jpg",
                new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        ArgumentCaptor<CreateBucketRequest> created = ArgumentCaptor.forClass(CreateBucketRequest.class);
        verify(client, times(2)).createBucket(created.capture());
        assertThat(created.getAllValues().stream().map(CreateBucketRequest::bucket))
                .containsExactly(PUBLIC_BUCKET, PRIVATE_BUCKET);

        ArgumentCaptor<PutBucketPolicyRequest> policy = ArgumentCaptor.forClass(PutBucketPolicyRequest.class);
        verify(client).putBucketPolicy(policy.capture());
        assertThat(policy.getValue().bucket()).isEqualTo(PUBLIC_BUCKET);
        assertThat(policy.getValue().policy())
                .contains("s3:GetObject")
                .contains("arn:aws:s3:::" + PUBLIC_BUCKET + "/*");
    }

    @Test
    void createBucketIfMissingSkipsCreationWhenDisabled() throws Exception {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(client, PUBLIC_BUCKET, PRIVATE_BUCKET, null, false);

        service.store(StorageVisibility.PRIVATE, "acquisition/photo.jpg",
                new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        verify(client, never()).createBucket(any(CreateBucketRequest.class));
        verify(client, never()).headBucket(any(HeadBucketRequest.class));
        verify(client, never()).putBucketPolicy(any(PutBucketPolicyRequest.class));
    }

    @Test
    void createBucketIfMissingCreatesBucketsOnceAcrossUploads() throws Exception {
        S3Client okClient = mock(S3Client.class);
        when(okClient.headBucket(any(HeadBucketRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("missing").build())
                .thenThrow(NoSuchBucketException.builder().message("missing").build());
        S3StorageService service = new S3StorageService(okClient, PUBLIC_BUCKET, PRIVATE_BUCKET, null, true);

        service.store(StorageVisibility.PUBLIC, "catalogue/a.jpg",
                new ByteArrayInputStream("a".getBytes()), 1, "image/jpeg");
        service.store(StorageVisibility.PRIVATE, "acquisition/b.jpg",
                new ByteArrayInputStream("b".getBytes()), 1, "image/jpeg");

        verify(okClient, times(2)).headBucket(any(HeadBucketRequest.class));
        verify(okClient, times(2)).createBucket(any(CreateBucketRequest.class));
        verify(okClient, times(1)).putBucketPolicy(any(PutBucketPolicyRequest.class));
    }

    @Test
    void legacySingleBucketConfigurationMapsBothVisibilitiesToIt() {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setEndpoint("http://localhost:9000");
        properties.setAccessKey("key");
        properties.setSecretKey("secret");
        properties.setBucket("revocart-local-media");

        S3StorageService service = new S3StorageService(properties);

        assertThat(service.bucketName(StorageVisibility.PUBLIC)).isEqualTo("revocart-local-media");
        assertThat(service.bucketName(StorageVisibility.PRIVATE)).isEqualTo("revocart-local-media");
        assertThat(service.resolveBucket(StorageVisibility.PUBLIC, null)).isEqualTo("revocart-local-media");
        assertThat(service.resolveBucket(StorageVisibility.PRIVATE, "explicit")).isEqualTo("explicit");
    }

    @Test
    void separateBucketConfigurationOverridesLegacyBucketForNewUploads() {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setEndpoint("http://localhost:9000");
        properties.setAccessKey("key");
        properties.setSecretKey("secret");
        properties.setBucket("revocart-old");
        properties.setPublicBucket("revocart-public-new");
        properties.setPrivateBucket("revocart-private-new");

        S3StorageService service = new S3StorageService(properties);

        assertThat(service.bucketName(StorageVisibility.PUBLIC)).isEqualTo("revocart-public-new");
        assertThat(service.bucketName(StorageVisibility.PRIVATE)).isEqualTo("revocart-private-new");
        // Existing records without stored bucket still resolve to the legacy bucket.
        assertThat(service.resolveBucket(StorageVisibility.PUBLIC, null)).isEqualTo("revocart-old");
        assertThat(service.resolveBucket(StorageVisibility.PUBLIC, "revocart-public-new"))
                .isEqualTo("revocart-public-new");
    }

    @Test
    void legacySingleBucketDoesNotGetPublicReadPolicy() throws Exception {
        S3Client client = mock(S3Client.class);
        S3StorageService service = new S3StorageService(client, "single", "single", null, true);

        service.store(StorageVisibility.PUBLIC, "file.jpg",
                new ByteArrayInputStream("data".getBytes()), 4, "image/jpeg");

        verify(client).headBucket(any(HeadBucketRequest.class));
        verify(client, never()).createBucket(any(CreateBucketRequest.class));
        verify(client, never()).putBucketPolicy(any(PutBucketPolicyRequest.class));
    }
}
