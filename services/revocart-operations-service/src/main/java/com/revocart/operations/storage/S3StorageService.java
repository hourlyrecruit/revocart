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
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;

public class S3StorageService implements StorageService {

    private final S3Client client;
    private final String publicBucket;
    private final String privateBucket;
    private final String legacyBucket;
    private final boolean createBucketIfMissing;
    private boolean bucketsEnsured;

    public S3StorageService(ObjectStorageProperties properties) {
        this(buildClient(properties), resolvePublicBucket(properties), resolvePrivateBucket(properties),
                blankToNull(properties.getBucket()), properties.isCreateBucketIfMissing());
    }

    // Visible for tests. A single bucket maps to both visibilities (legacy behaviour).
    S3StorageService(S3Client client, String bucket) {
        this(client, bucket, bucket, null, false);
    }

    // Visible for tests.
    S3StorageService(S3Client client, String publicBucket, String privateBucket, String legacyBucket,
                     boolean createBucketIfMissing) {
        this.client = client;
        this.publicBucket = blankToDefault(publicBucket, "revocart-public");
        this.privateBucket = blankToDefault(privateBucket, "revocart-private");
        this.legacyBucket = blankToNull(legacyBucket);
        this.createBucketIfMissing = createBucketIfMissing;
    }

    private static S3Client buildClient(ObjectStorageProperties properties) {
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
        return builder.build();
    }

    private static String resolvePublicBucket(ObjectStorageProperties properties) {
        return firstNonBlank(properties.getPublicBucket(), properties.getBucket(), "revocart-public");
    }

    private static String resolvePrivateBucket(ObjectStorageProperties properties) {
        return firstNonBlank(properties.getPrivateBucket(), properties.getBucket(), "revocart-private");
    }

    private static String firstNonBlank(String first, String second, String fallback) {
        if (first != null && !first.isBlank()) return first.trim();
        if (second != null && !second.isBlank()) return second.trim();
        return fallback;
    }

    @Override
    public void store(StorageVisibility visibility, String storageKey, InputStream content, long sizeBytes,
                      String contentType) throws IOException {
        ensureBucketsIfConfigured();
        String targetBucket = uploadBucket(visibility);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(targetBucket)
                .key(storageKey)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .build();
        client.putObject(request, RequestBody.fromInputStream(content, sizeBytes));
    }

    @Override
    public Resource load(StorageVisibility visibility, String storageKey, String storedBucket) {
        String targetBucket = resolveBucket(visibility, storedBucket);
        if (!existsInBucket(targetBucket, storageKey)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Attachment file was not found.");
        }
        return new S3StorageResource(client, targetBucket, storageKey);
    }

    @Override
    public void delete(StorageVisibility visibility, String storageKey, String storedBucket) {
        String targetBucket = resolveBucket(visibility, storedBucket);
        try {
            client.deleteObject(DeleteObjectRequest.builder().bucket(targetBucket).key(storageKey).build());
        } catch (S3Exception ignored) {
            // Best-effort cleanup.
        }
    }

    @Override
    public boolean exists(StorageVisibility visibility, String storageKey, String storedBucket) {
        return existsInBucket(resolveBucket(visibility, storedBucket), storageKey);
    }

    @Override
    public String bucketName(StorageVisibility visibility) {
        return uploadBucket(visibility);
    }

    private boolean existsInBucket(String targetBucket, String storageKey) {
        try {
            client.headObject(HeadObjectRequest.builder().bucket(targetBucket).key(storageKey).build());
            return true;
        } catch (S3Exception ex) {
            if (ex instanceof NoSuchKeyException || ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }

    private String uploadBucket(StorageVisibility visibility) {
        return normalize(visibility) == StorageVisibility.PUBLIC ? publicBucket : privateBucket;
    }

    /**
     * Resolves the bucket for an existing object. New objects persist their bucket.
     * NULL stored bucket means a record created before bucket identity was stored:
     * it resolves to the legacy S3_BUCKET when configured, else to the visibility bucket.
     */
    String resolveBucket(StorageVisibility visibility, String storedBucket) {
        if (storedBucket != null && !storedBucket.isBlank()) {
            return storedBucket.trim();
        }
        if (legacyBucket != null) {
            return legacyBucket;
        }
        return uploadBucket(visibility);
    }

    private synchronized void ensureBucketsIfConfigured() {
        if (!createBucketIfMissing || bucketsEnsured) {
            return;
        }
        ensureBucket(publicBucket);
        if (!publicBucket.equals(privateBucket)) {
            ensureBucket(privateBucket);
            // Only the dedicated public bucket gets anonymous read access.
            // A legacy single bucket shared by both visibilities stays private.
            applyPublicReadPolicy(publicBucket);
        }
        bucketsEnsured = true;
    }

    private void ensureBucket(String targetBucket) {
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(targetBucket).build());
        } catch (NoSuchBucketException ex) {
            client.createBucket(CreateBucketRequest.builder().bucket(targetBucket).build());
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                client.createBucket(CreateBucketRequest.builder().bucket(targetBucket).build());
            } else {
                throw ex;
            }
        }
    }

    private void applyPublicReadPolicy(String targetBucket) {
        String policy = """
                {
                  "Version": "2012-10-17",
                  "Statement": [
                    {
                      "Effect": "Allow",
                      "Principal": {"AWS": ["*"]},
                      "Action": ["s3:GetObject"],
                      "Resource": ["arn:aws:s3:::%s/*"]
                    }
                  ]
                }
                """.formatted(targetBucket);
        client.putBucketPolicy(PutBucketPolicyRequest.builder()
                .bucket(targetBucket)
                .policy(policy)
                .build());
    }

    private static StorageVisibility normalize(StorageVisibility visibility) {
        return visibility == null ? StorageVisibility.PRIVATE : visibility;
    }

    private static String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
