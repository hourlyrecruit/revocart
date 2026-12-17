package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.event.EventEnvelope;
import com.revocart.reporting.event.EventTypes;
import com.revocart.reporting.event.MalformedEventException;
import com.revocart.reporting.event.PayloadReader;
import com.revocart.reporting.repository.ProjectionRepository;
import com.revocart.reporting.repository.ProjectionRepository.RefurbCounter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;

/**
 * Turns Kafka events into read-model rows. One transaction per event: the dedupe row and the
 * projection commit together, so redelivery is harmless and a failure rolls back both.
 */
@Service
public class EventProjectionService {

    private static final Logger log = LoggerFactory.getLogger(EventProjectionService.class);
    private static final Set<String> CONDITIONS = Set.of("NEW", "USED", "REFURBISHED");

    private final ProjectionRepository repository;
    private final ReportingProperties properties;
    private final ObjectMapper objectMapper;
    private final ZoneId zone;

    public EventProjectionService(ProjectionRepository repository, ReportingProperties properties,
                                  ObjectMapper objectMapper, ZoneId reportZoneId) {
        this.repository = repository;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.zone = reportZoneId;
    }

    /** Entry point for the Kafka listener: raw JSON in, projection out. */
    @Transactional
    public void handleRaw(String raw) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(raw, EventEnvelope.class);
        } catch (Exception ex) {
            throw new MalformedEventException("Event is not valid JSON envelope", ex);
        }
        handle(envelope);
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            throw new MalformedEventException("Envelope is missing eventId or eventType");
        }
        if (!isSupported(event.eventType())) {
            log.debug("Ignoring unsupported event type {}", event.eventType());
            return;
        }
        if (!repository.markProcessed(event.eventId(), properties.getConsumerGroup(), event.eventType())) {
            log.debug("Duplicate event {} ({}) skipped", event.eventId(), event.eventType());
            return;
        }
        Instant at = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        PayloadReader p = new PayloadReader(event.payload());
        LocalDate day = at.atZone(zone).toLocalDate();

        switch (event.eventType()) {
            case EventTypes.ORDER_PLACED -> orderPlaced(p, day);
            case EventTypes.ORDER_CANCELLED -> orderCancelled(p, day);
            case EventTypes.PAYMENT_CAPTURED ->
                    repository.addCaptured(day, currency(p), p.requireDecimal("amount", "capturedAmount", "totalAmount"));
            case EventTypes.REFUND_COMPLETED ->
                    repository.addRefunded(day, currency(p), p.requireDecimal("amount", "refundAmount"));
            case EventTypes.PARTNER_PAYOUT_RECORDED -> repository.addPartnerPayout(
                    p.requireUuid("partnerId"), currency(p), p.requireDecimal("amount", "payoutAmount"), at);
            case EventTypes.PURCHASE_ORDER_CREATED -> purchaseOrder(p);
            case EventTypes.GOODS_RECEIVED -> goodsReceived(p);
            case EventTypes.PARTNER_APPROVED -> repository.setPartnerApproved(p.requireUuid("partnerId"), at);
            case EventTypes.INVENTORY_RECEIVED -> repository.addInventoryReceived(
                    day, p.requireUuid("productId"), Math.max(p.integer(0, "quantity", "receivedQuantity"), 0), at);
            case EventTypes.STOCK_AVAILABILITY_CHANGED -> repository.setAvailableQuantity(
                    day, p.requireUuid("productId"), Math.max(p.integer(0, "availableQuantity", "quantity"), 0));
            case EventTypes.DEVICE_INTAKE_COMPLETED -> repository.addRefurbishmentMetric(day, RefurbCounter.INTAKE);
            case EventTypes.QUALITY_CHECK_PASSED -> repository.addRefurbishmentMetric(day, RefurbCounter.PASSED);
            case EventTypes.QUALITY_CHECK_REJECTED -> repository.addRefurbishmentMetric(day, RefurbCounter.REJECTED);
            case EventTypes.REPAIR_BOOKED -> repository.upsertRepair(
                    p.requireUuid("repairJobId", "repairId"), at, "BOOKED", null, null, null, null, at);
            case EventTypes.REPAIR_STATUS_CHANGED -> repairStatus(p, at);
            case EventTypes.TECHNICIAN_ASSIGNED -> repository.upsertRepair(
                    p.requireUuid("repairJobId", "repairId"), null, null,
                    p.requireUuid("technicianId"), null, null, null, at);
            case EventTypes.SUPPORT_TICKET_CREATED -> repository.upsertSupportTicket(
                    p.requireUuid("ticketId"), p.string("category"), upper(p.string("priority")), "OPEN",
                    at, p.instant("slaDueAt", "slaDeadline"), false, null);
            case EventTypes.SUPPORT_TICKET_ESCALATED -> repository.upsertSupportTicket(
                    p.requireUuid("ticketId"), null, null, "ESCALATED", at, null, true, null);
            case EventTypes.SUPPORT_TICKET_RESOLVED -> repository.upsertSupportTicket(
                    p.requireUuid("ticketId"), null, null, "RESOLVED", at, null, false, at);
            default -> throw new IllegalStateException("Unhandled event type " + event.eventType());
        }
    }

    public static boolean isSupported(String eventType) {
        return switch (eventType) {
            case EventTypes.ORDER_PLACED, EventTypes.ORDER_CANCELLED, EventTypes.PAYMENT_CAPTURED,
                 EventTypes.REFUND_COMPLETED, EventTypes.PARTNER_PAYOUT_RECORDED,
                 EventTypes.PURCHASE_ORDER_CREATED, EventTypes.GOODS_RECEIVED, EventTypes.PARTNER_APPROVED,
                 EventTypes.INVENTORY_RECEIVED, EventTypes.STOCK_AVAILABILITY_CHANGED,
                 EventTypes.QUALITY_CHECK_PASSED, EventTypes.QUALITY_CHECK_REJECTED,
                 EventTypes.DEVICE_INTAKE_COMPLETED, EventTypes.REPAIR_BOOKED, EventTypes.REPAIR_STATUS_CHANGED,
                 EventTypes.TECHNICIAN_ASSIGNED, EventTypes.SUPPORT_TICKET_CREATED,
                 EventTypes.SUPPORT_TICKET_ESCALATED, EventTypes.SUPPORT_TICKET_RESOLVED -> true;
            default -> false;
        };
    }

    private void orderPlaced(PayloadReader p, LocalDate day) {
        String currency = currency(p);
        repository.addOrderPlaced(day, currency, p.requireDecimal("totalAmount", "grossAmount"));
        for (PayloadReader item : p.list("items", "lines")) {
            UUID productId = item.uuid("productId");
            if (productId == null) {
                continue;
            }
            repository.addProductSale(day, productId, condition(item), category(item),
                    Math.max(item.integer(1, "quantity"), 0),
                    item.decimal("lineTotal", "totalPrice") == null ? BigDecimal.ZERO
                            : item.decimal("lineTotal", "totalPrice"));
        }
    }

    private void orderCancelled(PayloadReader p, LocalDate day) {
        repository.addOrderCancelled(day, currency(p));
        for (PayloadReader item : p.list("items", "lines")) {
            UUID productId = item.uuid("productId");
            if (productId != null) {
                repository.addProductCancelled(day, productId, condition(item), category(item),
                        Math.max(item.integer(1, "quantity"), 0));
            }
        }
    }

    private void purchaseOrder(PayloadReader p) {
        int units = p.integer(-1, "totalUnits", "totalQuantity");
        if (units < 0) {
            units = p.list("items", "lines").stream().mapToInt(i -> i.integer(0, "quantity")).sum();
        }
        BigDecimal total = p.decimal("totalAmount", "totalValue");
        repository.addPurchaseOrder(p.requireUuid("partnerId", "supplierId"), currency(p),
                total == null ? BigDecimal.ZERO : total, units);
    }

    private void goodsReceived(PayloadReader p) {
        int units = p.integer(-1, "receivedUnits", "totalQuantity");
        if (units < 0) {
            units = p.list("items", "lines").stream().mapToInt(i -> i.integer(0, "quantity", "receivedQuantity")).sum();
        }
        repository.addGoodsReceived(p.requireUuid("partnerId", "supplierId"), units);
    }

    private void repairStatus(PayloadReader p, Instant at) {
        String status = upper(p.string("status", "newStatus"));
        String decision = upper(p.string("estimateDecision", "customerDecision"));
        if (decision != null && !decision.equals("APPROVED") && !decision.equals("REJECTED")) {
            decision = null;
        }
        Instant completed = "COMPLETED".equals(status) ? at : null;
        Instant cancelled = "CANCELLED".equals(status) ? at : null;
        repository.upsertRepair(p.requireUuid("repairJobId", "repairId"), null, status, null,
                decision, completed, cancelled, at);
    }

    private String currency(PayloadReader p) {
        String c = p.string("currency");
        return c == null || c.length() != 3 ? properties.getDefaultCurrency() : c.toUpperCase();
    }

    private static String condition(PayloadReader item) {
        String c = upper(item.string("conditionType", "condition"));
        return c != null && CONDITIONS.contains(c) ? c : "UNKNOWN";
    }

    private static String category(PayloadReader item) {
        String c = item.string("category");
        return c == null || c.isBlank() ? "UNKNOWN" : c;
    }

    private static String upper(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase();
    }
}
