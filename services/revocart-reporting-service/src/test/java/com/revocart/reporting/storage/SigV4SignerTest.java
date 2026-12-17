package com.revocart.reporting.storage;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Uses the worked examples from the AWS Signature V4 S3 documentation. */
class SigV4SignerTest {

    private final SigV4Signer signer = new SigV4Signer("AKIAIOSFODNN7EXAMPLE",
            "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "us-east-1", "s3");
    private final Instant at = Instant.parse("2013-05-24T00:00:00Z");

    @Test
    void presignedUrlMatchesAwsExample() {
        String query = signer.presignedQuery("GET", "examplebucket.s3.amazonaws.com", "/test.txt", at, 86400);
        assertTrue(query.endsWith("X-Amz-Signature=aeeed9bbccd4d02ee5c0109b86d86835f995330da4c265957d157751f604d404"),
                query);
    }

    @Test
    void headerSignatureMatchesAwsExample() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("host", "examplebucket.s3.amazonaws.com");
        headers.put("range", "bytes=0-9");
        headers.put("x-amz-content-sha256", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        headers.put("x-amz-date", "20130524T000000Z");
        String auth = signer.authorizationHeader("GET", "/test.txt", Map.of(), headers,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", at);
        assertEquals("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request,"
                + " SignedHeaders=host;range;x-amz-content-sha256;x-amz-date,"
                + " Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41", auth);
    }

    @Test
    void encodePathKeepsSlashes() {
        assertEquals("reports/sales%20summary/a.csv", SigV4Signer.encodePath("reports/sales summary/a.csv"));
    }
}
