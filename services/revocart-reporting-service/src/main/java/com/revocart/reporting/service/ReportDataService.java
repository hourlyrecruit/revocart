package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.dto.AnalyticsDtos.PartnerSettlementSummaryResponse;
import com.revocart.reporting.exception.ReportingException;
import com.revocart.reporting.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Produces the tabular (header + rows) content of each report code for CSV export. */
@Service
@Transactional(readOnly = true)
public class ReportDataService {

    public record Table(List<String> headers, List<List<Object>> rows) {
    }

    private final AnalyticsRepository repository;
    private final ReportingProperties properties;

    public ReportDataService(AnalyticsRepository repository, ReportingProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public Table build(String reportCode, Map<String, Object> filters) {
        LocalDate from = date(filters, "fromDate");
        LocalDate to = date(filters, "toDate");
        int limit = properties.getMaxExportRows();
        return switch (reportCode) {
            case "SALES_SUMMARY" -> fromMaps(repository.salesDaily(from, to, limit), List.of(
                    "report_date", "currency", "orders_placed_count", "gross_order_value",
                    "orders_cancelled_count", "reconciled_captured_value", "refunded_value"));
            case "INVENTORY_SUMMARY" -> fromMaps(repository.inventoryCurrent(to, limit),
                    List.of("product_id", "available_quantity"));
            case "REPAIR_SUMMARY" -> fromMaps(repository.repairJobs(from, to, limit), List.of(
                    "repair_job_id", "booked_at", "status", "technician_id", "estimate_decision",
                    "completed_at", "cancelled_at"));
            case "SUPPORT_SUMMARY" -> fromMaps(repository.supportTickets(from, to, limit), List.of(
                    "ticket_id", "category", "priority", "status", "created_at", "sla_due_at",
                    "escalated", "resolved_at"));
            case "PARTNER_SETTLEMENT_SUMMARY" -> partners(filters, limit);
            default -> throw ReportingException.badRequest("UNSUPPORTED_REPORT",
                    "No export is implemented for report code " + reportCode + ".");
        };
    }

    private Table partners(Map<String, Object> filters, int limit) {
        List<PartnerSettlementSummaryResponse> data;
        Object partner = filters.get("partnerId");
        if (partner != null) {
            data = repository.partnerSettlement(UUID.fromString(partner.toString())).stream().toList();
        } else {
            data = repository.allPartnerSettlements(limit);
        }
        List<String> headers = List.of("partner_id", "currency", "purchase_orders_count", "ordered_units",
                "goods_received_count", "received_units", "payable_value", "paid_value", "outstanding_value",
                "approved_at", "last_payout_at");
        List<List<Object>> rows = new ArrayList<>();
        for (PartnerSettlementSummaryResponse p : data) {
            rows.add(List.of(p.partnerId(), p.currency(), p.purchaseOrdersCount(), p.orderedUnits(),
                    p.goodsReceivedCount(), p.receivedUnits(), p.payableValue(), p.paidValue(),
                    p.outstandingValue(), p.approvedAt() == null ? "" : p.approvedAt(),
                    p.lastPayoutAt() == null ? "" : p.lastPayoutAt()));
        }
        return new Table(headers, rows);
    }

    private static Table fromMaps(List<Map<String, Object>> maps, List<String> headers) {
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> m : maps) {
            List<Object> row = new ArrayList<>();
            for (String h : headers) {
                row.add(m.get(h));
            }
            rows.add(row);
        }
        return new Table(headers, rows);
    }

    private static LocalDate date(Map<String, Object> filters, String key) {
        Object v = filters.get(key);
        if (v == null) {
            throw ReportingException.badRequest("INVALID_FILTER", "Missing filter " + key + ".");
        }
        return LocalDate.parse(v.toString());
    }

}
