package com.revocart.reporting.event.consumer;

import com.revocart.reporting.service.EventProjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Single listener over every topic the reporting read models depend on. Parsing, dedupe and
 * projection all live in {@link EventProjectionService}; failures bubble up to the
 * DefaultErrorHandler (retry, then DLQ).
 */
@Component
public class ReportingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ReportingEventConsumer.class);

    private final EventProjectionService projectionService;

    public ReportingEventConsumer(EventProjectionService projectionService) {
        this.projectionService = projectionService;
    }

    @KafkaListener(
            id = "reporting-projections",
            topics = {
                    "revocart.orders.placed.v1", "revocart.orders.lifecycle.v1",
                    "revocart.payment.status.v1", "revocart.payment.settlement.v1",
                    "revocart.procurement.po.v1", "revocart.partner.status.v1",
                    "revocart.inventory.stock.v1", "revocart.refurbishment.quality.v1",
                    "revocart.refurbishment.intake.v1", "revocart.repair.lifecycle.v1",
                    "revocart.workforce.assignment.v1", "revocart.support.ticket.v1"
            },
            groupId = "${spring.application.name}",
            autoStartup = "${revocart.reporting.kafka.consumer-enabled:true}")
    public void onMessage(String raw) {
        log.debug("Reporting event received ({} chars)", raw == null ? 0 : raw.length());
        projectionService.handleRaw(raw);
    }
}
