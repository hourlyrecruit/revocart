package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.StoredFile;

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

public record StoredFile(String storageKey, String originalFilename, String contentType, long sizeBytes) {
    }
