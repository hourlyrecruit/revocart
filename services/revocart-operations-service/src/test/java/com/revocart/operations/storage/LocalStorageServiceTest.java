package com.revocart.operations.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class LocalStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void storeLoadExistsDelete() throws Exception {
        LocalStorageService service = new LocalStorageService(tempDir.toString());
        String key = "abc.jpg";

        service.store(key, new ByteArrayInputStream("hello".getBytes()), 5, "image/jpeg");

        assertThat(service.exists(key)).isTrue();
        Resource resource = service.load(key);
        assertThat(resource.exists()).isTrue();
        assertThat(new String(resource.getInputStream().readAllBytes())).isEqualTo("hello");

        service.delete(key);
        assertThat(service.exists(key)).isFalse();
    }

    @Test
    void loadMissingThrows() {
        LocalStorageService service = new LocalStorageService(tempDir.toString());
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> service.load("missing.jpg"));
    }

    @Test
    void publicAndPrivateUploadsUseSeparateDirectories() throws Exception {
        LocalStorageService service = new LocalStorageService(tempDir.toString());

        service.store(StorageVisibility.PUBLIC, "same-key.jpg",
                new ByteArrayInputStream("public".getBytes()), 6, "image/jpeg");
        service.store(StorageVisibility.PRIVATE, "same-key.jpg",
                new ByteArrayInputStream("private".getBytes()), 7, "image/jpeg");

        assertThat(Files.exists(tempDir.resolve("public").resolve("same-key.jpg"))).isTrue();
        assertThat(Files.exists(tempDir.resolve("private").resolve("same-key.jpg"))).isTrue();
        assertThat(read(service.load(StorageVisibility.PUBLIC, "same-key.jpg", null))).isEqualTo("public");
        assertThat(read(service.load(StorageVisibility.PRIVATE, "same-key.jpg", null))).isEqualTo("private");
    }

    @Test
    void deleteTargetsOnlyTheSelectedVisibility() throws Exception {
        LocalStorageService service = new LocalStorageService(tempDir.toString());
        service.store(StorageVisibility.PUBLIC, "shared.jpg",
                new ByteArrayInputStream("public".getBytes()), 6, "image/jpeg");
        service.store(StorageVisibility.PRIVATE, "shared.jpg",
                new ByteArrayInputStream("private".getBytes()), 7, "image/jpeg");

        service.delete(StorageVisibility.PUBLIC, "shared.jpg", null);

        assertThat(service.exists(StorageVisibility.PUBLIC, "shared.jpg")).isFalse();
        assertThat(service.exists(StorageVisibility.PRIVATE, "shared.jpg")).isTrue();
    }

    @Test
    void existingRootLevelFileRemainsAccessible() throws Exception {
        LocalStorageService service = new LocalStorageService(tempDir.toString());
        Files.writeString(tempDir.resolve("legacy.jpg"), "legacy");

        Resource resource = service.load(StorageVisibility.PRIVATE, "legacy.jpg", null);

        assertThat(resource.exists()).isTrue();
        assertThat(read(resource)).isEqualTo("legacy");
        assertThat(service.exists(StorageVisibility.PRIVATE, "legacy.jpg")).isTrue();
    }

    private static String read(Resource resource) throws IOException {
        return new String(resource.getInputStream().readAllBytes());
    }
}
