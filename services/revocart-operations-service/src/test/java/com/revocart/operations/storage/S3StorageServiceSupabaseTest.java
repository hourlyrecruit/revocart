package com.revocart.operations.storage;

import com.revocart.operations.config.ObjectStorageProperties;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Optional integration test for real Supabase S3-compatible storage.
 *
 * <p>It is skipped unless all required Supabase S3 environment variables are set.
 * It does not create buckets; create the buckets in Supabase first and make the
 * public bucket publicly readable.
 */
class S3StorageServiceSupabaseTest {

    private static final String ENDPOINT = System.getenv("SUPABASE_S3_ENDPOINT");
    private static final String REGION = System.getenv("SUPABASE_S3_REGION");
    private static final String ACCESS_KEY = System.getenv("SUPABASE_S3_ACCESS_KEY");
    private static final String SECRET_KEY = System.getenv("SUPABASE_S3_SECRET_KEY");
    private static final String PUBLIC_BUCKET = System.getenv("SUPABASE_S3_PUBLIC_BUCKET");
    private static final String PRIVATE_BUCKET = System.getenv("SUPABASE_S3_PRIVATE_BUCKET");

    private static boolean configured() {
        return notBlank(ENDPOINT) && notBlank(REGION) && notBlank(ACCESS_KEY)
                && notBlank(SECRET_KEY) && notBlank(PUBLIC_BUCKET) && notBlank(PRIVATE_BUCKET);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private ObjectStorageProperties properties() {
        Assumptions.assumeTrue(configured(), "Supabase S3 environment variables are not set");

        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setType("s3");
        properties.setEndpoint(ENDPOINT);
        properties.setPublicBucket(PUBLIC_BUCKET);
        properties.setPrivateBucket(PRIVATE_BUCKET);
        properties.setAccessKey(ACCESS_KEY);
        properties.setSecretKey(SECRET_KEY);
        properties.setRegion(REGION == null ? "us-east-1" : REGION);
        properties.setPathStyleAccess(Boolean.parseBoolean(
                System.getenv().getOrDefault("SUPABASE_S3_PATH_STYLE_ACCESS", "true")));
        properties.setCreateBucketIfMissing(false);
        return properties;
    }

    @Test
    void publicAndPrivateUploadsUseSeparateBuckets() throws Exception {
        Assumptions.assumeTrue(configured(), "Supabase S3 environment variables are not set");

        S3StorageService service = new S3StorageService(properties());
        String publicKey = "supabase-test/" + UUID.randomUUID() + ".txt";
        String privateKey = "supabase-test/" + UUID.randomUUID() + ".txt";

        try {
            service.store(StorageVisibility.PUBLIC, publicKey,
                    new ByteArrayInputStream("public data".getBytes(StandardCharsets.UTF_8)), 11, "text/plain");
            service.store(StorageVisibility.PRIVATE, privateKey,
                    new ByteArrayInputStream("private data".getBytes(StandardCharsets.UTF_8)), 12, "text/plain");

            assertThat(service.bucketName(StorageVisibility.PUBLIC)).isEqualTo(PUBLIC_BUCKET);
            assertThat(service.bucketName(StorageVisibility.PRIVATE)).isEqualTo(PRIVATE_BUCKET);
            assertThat(service.exists(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET)).isTrue();
            assertThat(service.exists(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET)).isTrue();

            assertThat(read(service.load(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET))).isEqualTo("public data");
            assertThat(read(service.load(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET))).isEqualTo("private data");

            HttpResponse<String> publicResponse = anonymousGet(ENDPOINT + "/" + PUBLIC_BUCKET + "/" + publicKey);
            assertThat(publicResponse.statusCode()).isEqualTo(200);

            HttpResponse<String> privateResponse = anonymousGet(ENDPOINT + "/" + PRIVATE_BUCKET + "/" + privateKey);
            assertThat(privateResponse.statusCode()).isNotEqualTo(200);

            service.delete(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET);
            assertThat(service.exists(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET)).isFalse();
        } finally {
            service.delete(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET);
            service.delete(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET);
        }
    }

    private static String read(org.springframework.core.io.Resource resource) throws Exception {
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static HttpResponse<String> anonymousGet(String url) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}