package com.revocart.reporting.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;

/** Object storage for generated report files. */
public interface ReportStorage {

    void put(String objectKey, Path file, String contentType) throws IOException;

    void delete(String objectKey) throws IOException;

    /** Time-limited download URL; the file itself never streams through this service. */
    String presignedGetUrl(String objectKey, Duration ttl);
}
