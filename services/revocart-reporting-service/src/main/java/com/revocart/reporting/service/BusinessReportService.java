package com.revocart.reporting.service;

import com.revocart.reporting.dto.response.ExportFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface BusinessReportService {

    Map<String, Object> report(String reportType, String from, String to, UUID categoryId, UUID storeId);

    Map<String, Object> generateAndStore(String reportType, String from, String to, UUID categoryId,
                                         UUID storeId);

    List<Map<String, Object>> history(String reportType, int page, int size);

    ExportFile export(String reportType, String format, String from, String to, UUID categoryId, UUID storeId);
}
