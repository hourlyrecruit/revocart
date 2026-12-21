package com.revocart.operations.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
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
}
