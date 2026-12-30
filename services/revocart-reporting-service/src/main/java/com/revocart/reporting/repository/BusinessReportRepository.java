package com.revocart.reporting.repository;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.reporting.dto.response.ExportFile;
import com.revocart.reporting.service.ReportExportService;

import com.revocart.reporting.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import com.revocart.reporting.entity.ReportSnapshot;
import com.revocart.reporting.repository.ReportSnapshotRepository;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class BusinessReportRepository {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {
    };
    private static final Set<String> REPORT_TYPES = Set.of("financial", "sales", "acquisitions", "procurement",
            "refunds", "shipping", "warranty", "profit-loss", "gst", "supplier-payments");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ReportSnapshotRepository reportSnapshotRepository;
    private final ObjectMapper objectMapper;
    private final ReportExportService exportService;
    private final RestClient orderClient;
    private final RestClient paymentClient;
    private final RestClient operationsClient;
    private final RestClient supportClient;
    private final RestClient pricingClient;

    public BusinessReportRepository(
            ReportSnapshotRepository reportSnapshotRepository,
            ObjectMapper objectMapper,
            ReportExportService exportService,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken,
            @Value("${revocart.services.order-url:http://localhost:8086}") String orderUrl,
            @Value("${revocart.services.payment-url:http://localhost:8087}") String paymentUrl,
            @Value("${revocart.services.operations-url:http://localhost:8088}") String operationsUrl,
            @Value("${revocart.services.support-url:http://localhost:8089}") String supportUrl,
            @Value("${revocart.services.pricing-url:http://localhost:8085}") String pricingUrl) {
        this.reportSnapshotRepository = reportSnapshotRepository;
        this.objectMapper = objectMapper;
        this.exportService = exportService;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        this.orderClient = client(RevocartRestClients.builder().requestFactory(factory), orderUrl, internalToken);
        this.paymentClient = client(RevocartRestClients.builder().requestFactory(factory), paymentUrl, internalToken);
        this.operationsClient = client(RevocartRestClients.builder().requestFactory(factory), operationsUrl, internalToken);
        this.supportClient = client(RevocartRestClients.builder().requestFactory(factory), supportUrl, internalToken);
        this.pricingClient = client(RevocartRestClients.builder().requestFactory(factory), pricingUrl, internalToken);
    }

    public Map<String, Object> report(String reportType, String from, String to, UUID categoryId, UUID storeId) {
        String type = reportType == null ? "" : reportType.trim().toLowerCase(Locale.ROOT);
        if (!REPORT_TYPES.contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_TYPE", "Unsupported report type.");
        }
        validateDate(from, "from");
        validateDate(to, "to");
        Map<String, Object> orders = fetch(orderClient, "/internal/v1/orders/stats");
        Map<String, Object> payments = fetch(paymentClient, "/internal/v1/payments/stats");
        Map<String, Object> acquisitions = fetch(operationsClient, "/internal/v1/selling-requests/stats");
        Map<String, Object> warranty = fetch(supportClient, "/internal/v1/warranty/reports");
        Map<String, Object> gst = fetch(orderClient, "/internal/v1/gst/reports/summary");
        Map<String, Object> support = fetch(supportClient, "/internal/v1/support/stats");
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("reportType", type);
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("from", from);
        filters.put("to", to);
        filters.put("categoryId", categoryId);
        filters.put("storeId", storeId);
        report.put("filters", filters);
        report.put("generatedAt", java.time.Instant.now().toString());
        Map<String, Object> notes = new LinkedHashMap<>();
        if (from != null || to != null || categoryId != null || storeId != null) {
            notes.put("filtering", "Filters are applied where owning-service statistics support them; live stats endpoints currently provide aggregate totals.");
        }
        report.put("notes", notes);
        switch (type) {
            case "sales", "financial", "profit-loss" -> {
                report.put("sales", Map.of("orderStats", orders, "paymentStats", payments));
                report.put("gst", gst);
                report.put("refunds", payments.getOrDefault("refundedAmount", 0));
                report.put("shipping", Map.of("shippingCostSource", "Owning order and operations records; shipment-level cost totals are available in order shipments."));
            }
            case "acquisitions" -> report.put("acquisitions", acquisitions);
            case "procurement", "supplier-payments" -> report.put("procurement", fetch(operationsClient, "/internal/v1/procurement/stats"));
            case "refunds" -> report.put("refunds", Map.of(
                    "refundedAmount", payments.getOrDefault("refundedAmount", 0),
                    "gstCreditNotes", gst.getOrDefault("creditNotes", Map.of())));
            case "shipping" -> report.put("orders", orders);
            case "warranty" -> report.put("warranty", warranty);
            case "gst" -> report.put("gst", gst);
            default -> report.put("orders", orders);
        }
        if (type.equals("profit-loss")) {
            report.put("acquisitionCosts", acquisitions);
            report.put("warrantyCosts", warranty);
        }
        report.put("support", support);
        return report;
    }

    public Map<String, Object> generateAndStore(String reportType, String from, String to, UUID categoryId,
                                                UUID storeId) {
        Map<String, Object> report = report(reportType, from, to, categoryId, storeId);
        UUID id = UUID.randomUUID();
        String payload = objectMapper.writeValueAsString(report);
        String filters = objectMapper.writeValueAsString(report.get("filters"));
        ReportSnapshot snapshot = new ReportSnapshot();
        snapshot.setId(id);
        snapshot.setReportType(reportType.toLowerCase(Locale.ROOT));
        snapshot.setFilters(filters);
        snapshot.setPayload(payload);
        snapshot.setGeneratedAt(java.time.Instant.now());
        reportSnapshotRepository.save(snapshot);
        Map<String, Object> response = new LinkedHashMap<>(report);
        response.put("snapshotId", id);
        return response;
    }

    public List<Map<String, Object>> history(String reportType, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        org.springframework.data.domain.PageRequest pageable =
                org.springframework.data.domain.PageRequest.of(safePage, safeSize);
        List<ReportSnapshot> snapshots;
        if (reportType != null && !reportType.isBlank()) {
            snapshots = reportSnapshotRepository.findByReportTypeOrderByGeneratedAtDesc(
                    reportType.trim().toLowerCase(Locale.ROOT), pageable);
        } else {
            snapshots = reportSnapshotRepository.findAllByOrderByGeneratedAtDesc(pageable);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ReportSnapshot s : snapshots) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.getId());
            row.put("reportType", s.getReportType());
            row.put("filters", s.getFilters());
            row.put("generatedAt", s.getGeneratedAt());
            rows.add(row);
        }
        return rows;
    }

    public ExportFile export(String reportType, String format, String from, String to, UUID categoryId, UUID storeId) {
        String fmt = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("pdf", "xlsx").contains(fmt)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EXPORT_FORMAT", "Format must be pdf or xlsx.");
        }
        Map<String, Object> report = report(reportType, from, to, categoryId, storeId);
        String title = "RevoCart " + reportType + " report";
        byte[] bytes = "pdf".equals(fmt) ? exportService.exportPdf(title, report) : exportService.exportXlsx(title, report);
        String filename = "revocart-" + reportType.toLowerCase(Locale.ROOT) + "-"
                + LocalDateTime.now().format(TS_FMT) + "." + fmt;
        String contentType = "pdf".equals(fmt) ? "application/pdf"
                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        ReportSnapshot exportSnapshot = new ReportSnapshot();
        exportSnapshot.setId(UUID.randomUUID());
        exportSnapshot.setReportType(reportType.toLowerCase(Locale.ROOT));
        exportSnapshot.setFilters(objectMapper.writeValueAsString(report.get("filters")));
        exportSnapshot.setPayload(objectMapper.writeValueAsString(report));
        exportSnapshot.setGeneratedAt(java.time.Instant.now());
        reportSnapshotRepository.save(exportSnapshot);
        return new ExportFile(filename, contentType, bytes);
    }

    private Map<String, Object> fetch(RestClient client, String path) {
        try {
            Map<String, Object> body = client.get().uri(path).retrieve().body(MAP_TYPE);
            return body == null ? new LinkedHashMap<>() : body;
        } catch (RestClientResponseException ex) {
            Map<String, Object> unavailable = new LinkedHashMap<>();
            unavailable.put("available", false);
            unavailable.put("httpStatus", ex.getStatusCode().value());
            return unavailable;
        } catch (ResourceAccessException ex) {
            Map<String, Object> unavailable = new LinkedHashMap<>();
            unavailable.put("available", false);
            unavailable.put("error", "Owning service is currently unavailable.");
            return unavailable;
        } catch (RuntimeException ex) {
            Map<String, Object> unavailable = new LinkedHashMap<>();
            unavailable.put("available", false);
            unavailable.put("error", "Unable to load report section.");
            return unavailable;
        }
    }

    private RestClient client(RestClient.Builder builder, String baseUrl, String internalToken) {
        return builder.clone().baseUrl(baseUrl).defaultHeader("X-Internal-Token", internalToken).build();
    }

    private void validateDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE",
                    field + " must use ISO yyyy-MM-dd format.");
        }
    }
}
