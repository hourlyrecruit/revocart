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
    public void store(StorageVisibility visibility, String storageKey, InputStream content, long sizeBytes,
                      String contentType) throws IOException {
        Path target = resolveScopedPath(visibility, storageKey);
        if (target == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "Invalid upload path.");
        }
        Files.createDirectories(target.getParent());
        Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public Resource load(StorageVisibility visibility, String storageKey, String storedBucket) {
        Path scoped = resolveScopedPath(visibility, storageKey);
        if (scoped != null && Files.exists(scoped)) {
            return new FileSystemResource(scoped);
        }
        // Files stored before visibility directories were added live directly in the upload root.
        Path legacy = resolveLegacyPath(storageKey);
        if (legacy != null && Files.exists(legacy)) {
            return new FileSystemResource(legacy);
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Attachment file was not found.");
    }

    @Override
    public void delete(StorageVisibility visibility, String storageKey, String storedBucket) {
        try {
            Path scoped = resolveScopedPath(visibility, storageKey);
            if (scoped != null) {
                Files.deleteIfExists(scoped);
            }
            Path legacy = resolveLegacyPath(storageKey);
            if (legacy != null) {
                Files.deleteIfExists(legacy);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup.
        }
    }

    @Override
    public boolean exists(StorageVisibility visibility, String storageKey, String storedBucket) {
        Path scoped = resolveScopedPath(visibility, storageKey);
        if (scoped != null && Files.exists(scoped)) {
            return true;
        }
        Path legacy = resolveLegacyPath(storageKey);
        return legacy != null && Files.exists(legacy);
    }

    private Path resolveScopedPath(StorageVisibility visibility, String storageKey) {
        if (storageKey == null) return null;
        String scope = (visibility == null ? StorageVisibility.PRIVATE : visibility).name().toLowerCase();
        Path target = uploadRoot.resolve(scope).resolve(storageKey).normalize();
        return target.startsWith(uploadRoot) ? target : null;
    }

    private Path resolveLegacyPath(String storageKey) {
        if (storageKey == null) return null;
        Path target = uploadRoot.resolve(storageKey).normalize();
        return target.startsWith(uploadRoot) ? target : null;
    }
}
