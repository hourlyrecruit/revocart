package com.revocart.reporting.service.impl;

import com.revocart.reporting.dto.response.ExportFile;
import com.revocart.reporting.repository.BusinessReportRepository;
import com.revocart.reporting.service.BusinessReportService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BusinessReportServiceImpl implements BusinessReportService {

    private final BusinessReportRepository repository;

    public BusinessReportServiceImpl(BusinessReportRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<String, Object> report(String reportType, String from, String to, UUID categoryId, UUID storeId) {
        return repository.report(reportType, from, to, categoryId, storeId);
    }

    @Override
    public Map<String, Object> generateAndStore(String reportType, String from, String to, UUID categoryId,
                                                 UUID storeId) {
        return repository.generateAndStore(reportType, from, to, categoryId, storeId);
    }

    @Override
    public List<Map<String, Object>> history(String reportType, int page, int size) {
        return repository.history(reportType, page, size);
    }

    @Override
    public ExportFile export(String reportType, String format, String from, String to, UUID categoryId, UUID storeId) {
        return repository.export(reportType, format, from, to, categoryId, storeId);
    }
}
