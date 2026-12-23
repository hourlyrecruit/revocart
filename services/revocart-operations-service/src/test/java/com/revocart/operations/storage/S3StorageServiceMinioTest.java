package com.revocart.operations.storage;

import com.revocart.operations.config.ObjectStorageProperties;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class S3StorageServiceMinioTest {

    @Container
    static GenericContainer<?> minio = new GenericContainer<>(DockerImageName.parse("alpine/minio:RELEASE.2025-10-15T17-29-55Z"))
            .withCreateContainerCmdModifier(cmd -> cmd.withUser("root"))
            .withCommand("server", "/data")
            .withEnv("MINIO_ROOT_USER", "minioadmin")
            .withEnv("MINIO_ROOT_PASSWORD", "minioadmin")
            .withExposedPorts(9000);

    @Test
    void storeLoadExistsDeleteAgainstMinio() throws Exception {
        ObjectStorageProperties properties = new ObjectStorageProperties();
        properties.setType("s3");
        properties.setEndpoint("http://" + minio.getHost() + ":" + minio.getMappedPort(9000));
        properties.setBucket("revocart-test");
        properties.setAccessKey("minioadmin");
        properties.setSecretKey("minioadmin");
        properties.setRegion("us-east-1");
        properties.setPathStyleAccess(true);
        properties.setCreateBucketIfMissing(true);

        S3StorageService service = new S3StorageService(properties);
        String key = "test/hello.txt";

        service.store(key, new ByteArrayInputStream("hello minio".getBytes(StandardCharsets.UTF_8)), 11, "text/plain");

        assertThat(service.exists(key)).isTrue();
        assertThat(new String(service.load(key).getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("hello minio");

        service.delete(key);
        assertThat(service.exists(key)).isFalse();
    }
}
