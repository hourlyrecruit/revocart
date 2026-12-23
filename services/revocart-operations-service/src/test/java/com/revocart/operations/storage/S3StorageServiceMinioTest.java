package com.revocart.operations.storage;

import com.revocart.operations.config.ObjectStorageProperties;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class S3StorageServiceMinioTest {

    private static final String PUBLIC_BUCKET = "revocart-public-it";
    private static final String PRIVATE_BUCKET = "revocart-private-it";
    private static final String LEGACY_BUCKET = "revocart-legacy-it";

    @Container
    static GenericContainer<?> minio = new GenericContainer<>(DockerImageName.parse("alpine/minio:RELEASE.2025-10-15T17-29-55Z"))
            .withCreateContainerCmdModifier(cmd -> cmd.withUser("root"))
            .withCommand("server", "/data")
            .withEnv("MINIO_ROOT_USER", "minioadmin")
            .withEnv("MINIO_ROOT_PASSWORD", "minioadmin")
            .withExposedPorts(9000);

    private static ObjectStorageProperties properties(String publicBucket, String privateBucket, String legacyBucket) {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setType("s3");
        properties.setEndpoint(endpoint());
        properties.setPublicBucket(publicBucket);
        properties.setPrivateBucket(privateBucket);
        properties.setBucket(legacyBucket);
        properties.setAccessKey("minioadmin");
        properties.setSecretKey("minioadmin");
        properties.setRegion("us-east-1");
        properties.setPathStyleAccess(true);
        properties.setCreateBucketIfMissing(true);
        return properties;
    }

    private static String endpoint() {
        return "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
    }

    @Test
    void publicAndPrivateUploadsUseSeparateBuckets() throws Exception {
        S3StorageService service = new S3StorageService(properties(PUBLIC_BUCKET, PRIVATE_BUCKET, null));
        String publicKey = "catalogue/hello.txt";
        String privateKey = "acquisition/secret.txt";

        service.store(StorageVisibility.PUBLIC, publicKey,
                new ByteArrayInputStream("public data".getBytes(StandardCharsets.UTF_8)), 11, "text/plain");
        service.store(StorageVisibility.PRIVATE, privateKey,
                new ByteArrayInputStream("private data".getBytes(StandardCharsets.UTF_8)), 12, "text/plain");

        assertThat(service.bucketName(StorageVisibility.PUBLIC)).isEqualTo(PUBLIC_BUCKET);
        assertThat(service.bucketName(StorageVisibility.PRIVATE)).isEqualTo(PRIVATE_BUCKET);
        assertThat(service.exists(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET)).isTrue();
        assertThat(service.exists(StorageVisibility.PUBLIC, publicKey, PRIVATE_BUCKET)).isFalse();
        assertThat(service.exists(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET)).isTrue();
        assertThat(service.exists(StorageVisibility.PRIVATE, privateKey, PUBLIC_BUCKET)).isFalse();

        assertThat(read(service.load(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET))).isEqualTo("public data");
        assertThat(read(service.load(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET))).isEqualTo("private data");

        HttpResponse<String> publicResponse = anonymousGet(endpoint() + "/" + PUBLIC_BUCKET + "/" + publicKey);
        assertThat(publicResponse.statusCode()).isEqualTo(200);
        assertThat(publicResponse.body()).isEqualTo("public data");

        HttpResponse<String> privateResponse = anonymousGet(endpoint() + "/" + PRIVATE_BUCKET + "/" + privateKey);
        assertThat(privateResponse.statusCode()).isEqualTo(403);

        service.delete(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET);
        assertThat(service.exists(StorageVisibility.PUBLIC, publicKey, PUBLIC_BUCKET)).isFalse();
        assertThat(service.exists(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET)).isTrue();

        service.delete(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET);
        assertThat(service.exists(StorageVisibility.PRIVATE, privateKey, PRIVATE_BUCKET)).isFalse();
    }

    @Test
    void legacySingleBucketConfigurationRemainsCompatible() throws Exception {
        S3StorageService service = new S3StorageService(properties(null, null, LEGACY_BUCKET));
        String key = "legacy/hello.txt";

        assertThat(service.bucketName(StorageVisibility.PUBLIC)).isEqualTo(LEGACY_BUCKET);
        assertThat(service.bucketName(StorageVisibility.PRIVATE)).isEqualTo(LEGACY_BUCKET);

        service.store(StorageVisibility.PUBLIC, key,
                new ByteArrayInputStream("legacy".getBytes(StandardCharsets.UTF_8)), 6, "text/plain");

        // Existing records have NULL stored bucket and must resolve to the legacy bucket.
        assertThat(service.exists(StorageVisibility.PUBLIC, key, null)).isTrue();
        assertThat(read(service.load(StorageVisibility.PUBLIC, key, null))).isEqualTo("legacy");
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
