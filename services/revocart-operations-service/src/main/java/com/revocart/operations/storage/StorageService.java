package com.revocart.operations.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

public interface StorageService {

    void store(String storageKey, InputStream content, long sizeBytes, String contentType) throws IOException;

    Resource load(String storageKey);

    void delete(String storageKey);

    boolean exists(String storageKey);
}
