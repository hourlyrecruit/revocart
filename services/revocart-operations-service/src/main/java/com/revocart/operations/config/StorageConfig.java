package com.revocart.operations.config;

import com.revocart.operations.storage.LocalStorageService;
import com.revocart.operations.storage.S3StorageService;
import com.revocart.operations.storage.StorageService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    @Bean
    @ConditionalOnProperty(name = "revocart.storage.type", havingValue = "s3")
    public StorageService s3StorageService(ObjectStorageProperties properties) {
        return new S3StorageService(properties);
    }

    @Bean
    @ConditionalOnProperty(name = "revocart.storage.type", havingValue = "local", matchIfMissing = true)
    public StorageService localStorageService(ObjectStorageProperties properties) {
        return new LocalStorageService(properties.getLocalUploadDir() == null
                ? "./data/uploads/acquisition" : properties.getLocalUploadDir());
    }
}
