package com.revocart.reporting.dto.response;

public record ExportFile(String filename, String contentType, byte[] bytes) {
}
