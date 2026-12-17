package com.revocart.operations.dto.response;

import org.springframework.core.io.Resource;

public record AttachmentDownload(Resource resource, String originalFilename, String contentType) {
    }
