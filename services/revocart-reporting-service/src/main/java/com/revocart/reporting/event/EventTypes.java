package com.revocart.reporting.event;

import java.util.List;

/** Event types and topics consumed / produced by the reporting service (Module 10 catalog). */
public final class EventTypes {

    private EventTypes() {
    }

    public static final String ORDER_PLACED = "OrderPlaced";
    public static final String ORDER_CANCELLED = "OrderCancelled";
    public static final String PAYMENT_CAPTURED = "PaymentCaptured";
    public static final String REFUND_COMPLETED = "RefundCompleted";
    public static final String PARTNER_PAYOUT_RECORDED = "PartnerPayoutRecorded";
    public static final String PURCHASE_ORDER_CREATED = "PurchaseOrderCreated";
    public static final String GOODS_RECEIVED = "GoodsReceived";
    public static final String PARTNER_APPROVED = "PartnerApproved";
    public static final String INVENTORY_RECEIVED = "InventoryReceived";
    public static final String STOCK_AVAILABILITY_CHANGED = "StockAvailabilityChanged";
    public static final String QUALITY_CHECK_PASSED = "QualityCheckPassed";
    public static final String QUALITY_CHECK_REJECTED = "QualityCheckRejected";
    public static final String DEVICE_INTAKE_COMPLETED = "DeviceIntakeCompleted";
    public static final String REPAIR_BOOKED = "RepairBooked";
    public static final String REPAIR_STATUS_CHANGED = "RepairStatusChanged";
    public static final String TECHNICIAN_ASSIGNED = "TechnicianAssigned";
    public static final String SUPPORT_TICKET_CREATED = "SupportTicketCreated";
    public static final String SUPPORT_TICKET_ESCALATED = "SupportTicketEscalated";
    public static final String SUPPORT_TICKET_RESOLVED = "SupportTicketResolved";

    public static final String TOPIC_EXPORT = "revocart.reporting.export.v1";
    public static final String SCHEDULED_REPORT_GENERATED = "ScheduledReportGenerated";

    /** Topics the projection consumer subscribes to. */
    public static final List<String> CONSUMED_TOPICS = List.of(
            "revocart.orders.placed.v1",
            "revocart.orders.lifecycle.v1",
            "revocart.payment.status.v1",
            "revocart.payment.settlement.v1",
            "revocart.procurement.po.v1",
            "revocart.partner.status.v1",
            "revocart.inventory.stock.v1",
            "revocart.refurbishment.quality.v1",
            "revocart.refurbishment.intake.v1",
            "revocart.repair.lifecycle.v1",
            "revocart.workforce.assignment.v1",
            "revocart.support.ticket.v1");
}
