package com.revocart.operations.storage;

import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

public class LocalStorageService implements StorageService {

    private final Path uploadRoot;

    public LocalStorageService(String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public void store(String storageKey, InputStream content, long sizeBytes, String contentType) throws IOException {
        Files.createDirectories(uploadRoot);
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "Invalid upload path.");
        }
        Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public Resource load(String storageKey) {
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Attachment file was not found.");
        }
        return new FileSystemResource(target);
    }

    @Override
    public void delete(String storageKey) {
        try {
            Path target = uploadRoot.resolve(storageKey).normalize();
            if (target.startsWith(uploadRoot)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup.
        }
    }

    @Override
    public boolean exists(String storageKey) {
        Path target = uploadRoot.resolve(storageKey).normalize();
        return target.startsWith(uploadRoot) && Files.exists(target);
    }
}
