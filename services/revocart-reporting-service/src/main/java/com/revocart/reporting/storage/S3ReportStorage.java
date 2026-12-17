package com.revocart.reporting.storage;

import com.revocart.reporting.config.ObjectStorageProperties;
import com.revocart.reporting.config.ReportingProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Path-style S3 / MinIO client on java.net.http with a hand-rolled SigV4 signature, so no AWS
 * SDK dependency (and no pom change) is needed. Settings come from the existing
 * {@code revocart.storage.*} properties.
 */
@Component
public class S3ReportStorage implements ReportStorage {

    private final ObjectStorageProperties storage;
    private final SigV4Signer signer;
    private final HttpClient http;
    private final Clock clock;

    public S3ReportStorage(ObjectStorageProperties storage, ReportingProperties properties, Clock reportingClock) {
        this.storage = storage;
        this.signer = new SigV4Signer(storage.getAccessKey(), storage.getSecretKey(),
                properties.getStorageRegion(), "s3");
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.clock = reportingClock;
    }

    private URI base() {
        return URI.create(storage.getEndpoint());
    }

    private String host() {
        URI uri = base();
        int port = uri.getPort();
        boolean defaultPort = port == -1 || (port == 80 && "http".equals(uri.getScheme()))
                || (port == 443 && "https".equals(uri.getScheme()));
        return defaultPort ? uri.getHost() : uri.getHost() + ":" + port;
    }

    private String canonicalPath(String objectKey) {
        return "/" + SigV4Signer.encode(storage.getBucket()) + "/" + SigV4Signer.encodePath(objectKey);
    }

    private String urlFor(String objectKey) {
        return base().getScheme() + "://" + host() + canonicalPath(objectKey);
    }

    @Override
    public void put(String objectKey, Path file, String contentType) throws IOException {
        byte[] body = Files.readAllBytes(file);
        send("PUT", objectKey, HttpRequest.BodyPublishers.ofByteArray(body),
                SigV4Signer.sha256Hex(body), contentType);
    }

    @Override
    public void delete(String objectKey) throws IOException {
        send("DELETE", objectKey, HttpRequest.BodyPublishers.noBody(),
                SigV4Signer.sha256Hex(new byte[0]), null);
    }

    private void send(String method, String objectKey, HttpRequest.BodyPublisher body,
                      String payloadHash, String contentType) throws IOException {
        Instant now = clock.instant();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("host", host());
        headers.put("x-amz-content-sha256", payloadHash);
        headers.put("x-amz-date", SigV4Signer.amzDate(now));
        String auth = signer.authorizationHeader(method, canonicalPath(objectKey), Map.of(), headers, payloadHash, now);

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(urlFor(objectKey)))
                .timeout(Duration.ofSeconds(60))
                .header("x-amz-content-sha256", payloadHash)
                .header("x-amz-date", SigV4Signer.amzDate(now))
                .header("Authorization", auth)
                .method(method, body);
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        try {
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            // DELETE of an already-missing object (404) is fine; everything else non-2xx is a failure.
            if (!(status / 100 == 2 || ("DELETE".equals(method) && status == 404))) {
                throw new IOException("Object storage " + method + " failed with HTTP " + status);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while calling object storage", ex);
        }
    }

    @Override
    public String presignedGetUrl(String objectKey, Duration ttl) {
        String query = signer.presignedQuery("GET", host(), canonicalPath(objectKey), clock.instant(), ttl.toSeconds());
        return urlFor(objectKey) + "?" + query;
    }
}
