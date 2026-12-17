package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.event.EventEnvelope;
import com.revocart.reporting.event.EventTypes;
import com.revocart.reporting.event.MalformedEventException;
import com.revocart.reporting.repository.ProjectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventProjectionServiceTest {

    private static final String GROUP = "revocart-reporting-service";

    @Mock
    private ProjectionRepository repository;

    private EventProjectionService service;

    @BeforeEach
    void setUp() {
        service = new EventProjectionService(repository, new ReportingProperties(), new ObjectMapper(),
                ZoneId.of("Asia/Kolkata"));
        when(repository.markProcessed(any(), eq(GROUP), any())).thenReturn(true);
    }

    private EventEnvelope event(String type, Instant at, Map<String, Object> payload) {
        return new EventEnvelope(UUID.randomUUID(), type, "1.0", at, "test", "corr", "agg", "trace", payload);
    }

    @Test
    void orderPlacedAddsOperationalSalesInReportZoneDay() {
        // 2026-03-01T20:00Z is already 2026-03-02 01:30 in Kolkata
        UUID product = UUID.randomUUID();
        service.handle(event(EventTypes.ORDER_PLACED, Instant.parse("2026-03-01T20:00:00Z"), Map.of(
                "orderId", UUID.randomUUID().toString(), "totalAmount", "1500.50", "currency", "INR",
                "items", List.of(Map.of("productId", product.toString(), "conditionType", "REFURBISHED",
                        "category", "PHONE", "quantity", 2, "lineTotal", "1500.50")))));

        LocalDate day = LocalDate.of(2026, 3, 2);
        verify(repository).addOrderPlaced(day, "INR", new BigDecimal("1500.50"));
        verify(repository).addProductSale(day, product, "REFURBISHED", "PHONE", 2, new BigDecimal("1500.50"));
    }

    @Test
    void duplicateEventIsSkipped() {
        EventEnvelope e = event(EventTypes.PAYMENT_CAPTURED, Instant.now(), Map.of("amount", "10"));
        when(repository.markProcessed(e.eventId(), GROUP, e.eventType())).thenReturn(false);
        service.handle(e);
        verify(repository, never()).addCaptured(any(), any(), any());
    }

    @Test
    void unsupportedEventTypeIsIgnoredWithoutDedupeRow() {
        service.handle(event("SomethingElse", Instant.now(), Map.of()));
        verify(repository, never()).markProcessed(any(), any(), any());
    }

    @Test
    void missingRequiredFieldIsMalformed() {
        assertThrows(MalformedEventException.class, () ->
                service.handle(event(EventTypes.PARTNER_PAYOUT_RECORDED, Instant.now(), Map.of("amount", "5"))));
    }

    @Test
    void invalidJsonIsMalformed() {
        assertThrows(MalformedEventException.class, () -> service.handleRaw("{not json"));
    }

    @Test
    void refundAndPayoutUseTheirOwnColumns() {
        UUID partner = UUID.randomUUID();
        Instant at = Instant.parse("2026-03-05T06:00:00Z");
        service.handle(event(EventTypes.REFUND_COMPLETED, at, Map.of("amount", "99.00")));
        service.handle(event(EventTypes.PARTNER_PAYOUT_RECORDED, at,
                Map.of("partnerId", partner.toString(), "amount", "250")));
        verify(repository).addRefunded(LocalDate.of(2026, 3, 5), "INR", new BigDecimal("99.00"));
        verify(repository).addPartnerPayout(partner, "INR", new BigDecimal("250"), at);
    }

    @Test
    void supportLifecycleUsesTicketStatuses() {
        UUID ticket = UUID.randomUUID();
        Instant at = Instant.parse("2026-03-05T06:00:00Z");
        service.handle(event(EventTypes.SUPPORT_TICKET_ESCALATED, at, Map.of("ticketId", ticket.toString())));
        verify(repository).upsertSupportTicket(ticket, null, null, "ESCALATED", at, null, true, null);
    }
}
