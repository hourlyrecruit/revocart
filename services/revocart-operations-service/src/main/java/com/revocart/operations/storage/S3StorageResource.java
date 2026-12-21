package com.revocart.operations.storage;

import org.springframework.core.io.AbstractResource;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.io.IOException;
import java.io.InputStream;

public class S3StorageResource extends AbstractResource {

    private final S3Client client;
    private final String bucket;
    private final String key;

    public S3StorageResource(S3Client client, String bucket, String key) {
        this.client = client;
        this.bucket = bucket;
        this.key = key;
    }

    @Override
    public String getDescription() {
        return "S3 object [" + bucket + "/" + key + "]";
    }

    @Override
    public String getFilename() {
        int slash = key.lastIndexOf('/');
        return slash >= 0 ? key.substring(slash + 1) : key;
    }

    @Override
    public InputStream getInputStream() throws IOException {
        ResponseInputStream<GetObjectResponse> response = client.getObject(
                GetObjectRequest.builder().bucket(bucket).key(key).build());
        return response;
    }

    @Override
    public boolean exists() {
        try {
            client.headObject(software.amazon.awssdk.services.s3.model.HeadObjectRequest.builder()
                    .bucket(bucket).key(key).build());
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}
