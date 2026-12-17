package com.revocart.reporting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Response models for the five admin analytics endpoints. */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    // ---- sales -----------------------------------------------------------------------------
    /** Operational figures come from OrderPlaced (estimates), never mixed with reconciled money. */
    public record OperationalMetrics(long ordersPlacedCount, BigDecimal grossOrderValue, long ordersCancelledCount) {
    }

    /** Reconciled figures come from payment events (PaymentCaptured, RefundCompleted). */
    public record ReconciledFinancialMetrics(BigDecimal capturedPaymentValue, BigDecimal refundedValue,
                                             BigDecimal netReconciledRevenue) {
    }

    public record ConditionBreakdown(String conditionType, long unitsSold, BigDecimal grossRevenue) {
    }

    public record SalesSummaryResponse(LocalDate fromDate, LocalDate toDate, String currency,
                                       OperationalMetrics operationalMetrics,
                                       ReconciledFinancialMetrics reconciledFinancialMetrics,
                                       List<ConditionBreakdown> conditionBreakdown) {
    }

    // ---- inventory -------------------------------------------------------------------------
    public record LowStockItem(UUID productId, int availableQuantity) {
    }

    public record RefurbishmentMetrics(long intakeCount, long qualityPassedCount, long qualityRejectedCount,
                                       Double qualityPassRate) {
    }

    public record InventorySummaryResponse(LocalDate fromDate, LocalDate toDate, long trackedProducts,
                                           long totalAvailableUnits, long outOfStockProducts,
                                           long receivedUnits, int lowStockThreshold,
                                           List<LowStockItem> lowStock, RefurbishmentMetrics refurbishment) {
    }

    // ---- repairs ---------------------------------------------------------------------------
    public record TechnicianLoad(UUID technicianId, long assignedJobs, long completedJobs) {
    }

    public record RepairSummaryResponse(LocalDate fromDate, LocalDate toDate, long bookedCount,
                                        long completedCount, long cancelledCount,
                                        long estimatesApproved, long estimatesRejected,
                                        Double estimateApprovalRate, Double averageTurnaroundHours,
                                        Map<String, Long> statusBreakdown, List<TechnicianLoad> technicianWorkload) {
    }

    // ---- support ---------------------------------------------------------------------------
    public record SupportSummaryResponse(LocalDate fromDate, LocalDate toDate, long ticketsCreated,
                                         long ticketsResolved, long ticketsEscalated, long openTickets,
                                         long slaBreachedCount, Double slaComplianceRate,
                                         Double averageResolutionHours, Map<String, Long> byPriority) {
    }

    // ---- partner settlement ----------------------------------------------------------------
    public record PartnerSettlementSummaryResponse(UUID partnerId, String currency, long purchaseOrdersCount,
                                                   long orderedUnits, long goodsReceivedCount, long receivedUnits,
                                                   BigDecimal payableValue, BigDecimal paidValue,
                                                   BigDecimal outstandingValue, Instant approvedAt,
                                                   Instant lastPayoutAt) {
    }
}
