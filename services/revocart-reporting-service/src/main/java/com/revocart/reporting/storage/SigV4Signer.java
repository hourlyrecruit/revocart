package com.revocart.reporting.storage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Minimal AWS Signature V4 (service "s3") so the reporting service can talk to MinIO / S3 with
 * only the JDK. Supports header signing and query (presigned URL) signing.
 */
public final class SigV4Signer {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final String accessKey;
    private final String secretKey;
    private final String region;
    private final String service;

    public SigV4Signer(String accessKey, String secretKey, String region, String service) {
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.region = region;
        this.service = service;
    }

    public static String amzDate(Instant t) {
        return AMZ_DATE.format(t);
    }

    public static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * Signs a request and returns the Authorization header value.
     *
     * @param headers headers to sign (lower-case names); must include host and x-amz-date
     */
    public String authorizationHeader(String method, String canonicalUri, Map<String, String> query,
                                      Map<String, String> headers, String payloadHash, Instant now) {
        TreeMap<String, String> sorted = new TreeMap<>(headers);
        String signedHeaders = String.join(";", sorted.keySet());
        String canonicalRequest = canonicalRequest(method, canonicalUri, query, sorted, signedHeaders, payloadHash);
        String scope = DATE_STAMP.format(now) + "/" + region + "/" + service + "/aws4_request";
        String signature = signature(canonicalRequest, now, scope);
        return "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + scope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;
    }

    /** Returns the full query string (including X-Amz-Signature) for a presigned request. */
    public String presignedQuery(String method, String host, String canonicalUri, Instant now, long expiresSeconds) {
        String scope = DATE_STAMP.format(now) + "/" + region + "/" + service + "/aws4_request";
        TreeMap<String, String> query = new TreeMap<>();
        query.put("X-Amz-Algorithm", "AWS4-HMAC-SHA256");
        query.put("X-Amz-Credential", accessKey + "/" + scope);
        query.put("X-Amz-Date", amzDate(now));
        query.put("X-Amz-Expires", Long.toString(expiresSeconds));
        query.put("X-Amz-SignedHeaders", "host");
        TreeMap<String, String> headers = new TreeMap<>();
        headers.put("host", host);
        String canonicalRequest = canonicalRequest(method, canonicalUri, query, headers, "host", "UNSIGNED-PAYLOAD");
        String signature = signature(canonicalRequest, now, scope);
        return canonicalQuery(query) + "&X-Amz-Signature=" + signature;
    }

    String canonicalRequest(String method, String canonicalUri, Map<String, String> query,
                            TreeMap<String, String> headers, String signedHeaders, String payloadHash) {
        StringBuilder sb = new StringBuilder();
        sb.append(method).append('\n').append(canonicalUri).append('\n')
                .append(canonicalQuery(query)).append('\n');
        headers.forEach((k, v) -> sb.append(k).append(':').append(v.trim()).append('\n'));
        sb.append('\n').append(signedHeaders).append('\n').append(payloadHash);
        return sb.toString();
    }

    private static String canonicalQuery(Map<String, String> query) {
        List<String> parts = new ArrayList<>();
        query.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> parts.add(encode(e.getKey()) + "=" + encode(e.getValue())));
        return String.join("&", parts);
    }

    private String signature(String canonicalRequest, Instant now, String scope) {
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate(now) + "\n" + scope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        byte[] kDate = hmac(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), DATE_STAMP.format(now));
        byte[] kRegion = hmac(kDate, region);
        byte[] kService = hmac(kRegion, service);
        byte[] kSigning = hmac(kService, "aws4_request");
        return HexFormat.of().formatHex(hmac(kSigning, stringToSign));
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** RFC 3986 percent-encoding as required by SigV4 (space = %20, '/' encoded). */
    public static String encode(String value) {
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xff);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~') {
                sb.append(c);
            } else {
                sb.append('%').append(String.format("%02X", b & 0xff));
            }
        }
        return sb.toString();
    }

    /** Encodes an object key path, keeping '/' separators. */
    public static String encodePath(String path) {
        List<String> segments = new ArrayList<>();
        for (String seg : path.split("/", -1)) {
            segments.add(encode(seg));
        }
        return String.join("/", segments);
    }
}
