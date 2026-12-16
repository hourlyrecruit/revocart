package com.revocart.operations.service;

import com.revocart.operations.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class AcquisitionUploadService {

    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp");

    private final Path uploadRoot;

    public AcquisitionUploadService(
            @Value("${revocart.storage.local-upload-dir:./data/uploads/acquisition}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Please select a file to upload.");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                    "Each file must be 10 MB or smaller.");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_FILE_TYPE",
                    "Only JPEG, PNG and WebP product photos are accepted.");
        }
        String original = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "upload" : Paths.get(file.getOriginalFilename()).getFileName().toString();
        if (original.length() > 255) {
            original = original.substring(original.length() - 255);
        }
        String extension = switch (contentType) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".bin";
        };
        String storageKey = UUID.randomUUID().toString().replace("-", "") + extension;
        try {
            Files.createDirectories(uploadRoot);
            Path target = uploadRoot.resolve(storageKey).normalize();
            if (!target.startsWith(uploadRoot)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "Invalid upload path.");
            }
            file.transferTo(target);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_FAILED",
                    "Unable to store the uploaded file. Please try again.");
        }
        return new StoredFile(storageKey, original, contentType, file.getSize());
    }

    public Resource load(String storageKey) {
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Attachment file was not found.");
        }
        return new FileSystemResource(target);
    }

    public void deleteQuietly(String storageKey) {
        try {
            Path target = uploadRoot.resolve(storageKey).normalize();
            if (target.startsWith(uploadRoot)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup after a failed metadata insert.
        }
    }

    public record StoredFile(String storageKey, String originalFilename, String contentType, long sizeBytes) {
    }
}
