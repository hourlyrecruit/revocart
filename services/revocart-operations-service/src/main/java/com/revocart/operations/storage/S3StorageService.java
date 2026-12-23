package com.revocart.operations.storage;

import com.revocart.operations.config.ObjectStorageProperties;
import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;

public class S3StorageService implements StorageService {

    private final S3Client client;
    private final String bucket;
    private final boolean createBucketIfMissing;

    public S3StorageService(ObjectStorageProperties properties) {
        this.bucket = properties.getBucket();
        this.createBucketIfMissing = properties.isCreateBucketIfMissing();
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(blankToDefault(properties.getRegion(), "us-east-1")))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.getAccessKey(), properties.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(properties.isPathStyleAccess())
                        .build());
        String endpoint = properties.getEndpoint();
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        this.client = builder.build();
    }

    // Visible for tests.
    S3StorageService(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
        this.createBucketIfMissing = false;
    }

    @Override
    public void store(String storageKey, InputStream content, long sizeBytes, String contentType) throws IOException {
        if (createBucketIfMissing) {
            ensureBucket();
        }
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .build();
        client.putObject(request, RequestBody.fromInputStream(content, sizeBytes));
    }

    @Override
    public Resource load(String storageKey) {
        if (!exists(storageKey)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Attachment file was not found.");
        }
        return new S3StorageResource(client, bucket, storageKey);
    }

    @Override
    public void delete(String storageKey) {
        try {
            client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
        } catch (S3Exception ignored) {
            // Best-effort cleanup.
        }
    }

    @Override
    public boolean exists(String storageKey) {
        try {
            client.headObject(HeadObjectRequest.builder().bucket(bucket).key(storageKey).build());
            return true;
        } catch (S3Exception ex) {
            if (ex instanceof NoSuchKeyException || ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }

    private void ensureBucket() {
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException ex) {
            client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            } else {
                throw ex;
            }
        }
    }

    private static String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }
}
