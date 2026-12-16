package com.revocart.inventoryrefurb.config;

import com.revocart.inventoryrefurb.service.InventoryStockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Releases stale checkout reservations so abandoned checkouts do not hold stock forever.
 * The reservation TTL is configurable through {@code revocart.inventory.reservation-ttl}
 * (ISO-8601 duration, default {@code PT15M}); the scan interval is configurable through
 * {@code revocart.inventory.reservation-expiry-scan-ms}.
 */
@Component
public class ReservationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);

    private final InventoryStockService inventoryStockService;

    public ReservationExpiryJob(InventoryStockService inventoryStockService) {
        this.inventoryStockService = inventoryStockService;
    }

    @Scheduled(
            fixedDelayString = "${revocart.inventory.reservation-expiry-scan-ms:60000}",
            initialDelayString = "${revocart.inventory.reservation-expiry-scan-ms:60000}"
    )
    public void releaseExpiredReservations() {
        int released = inventoryStockService.expireOverdueReservations();
        if (released > 0) {
            log.info("Released {} expired inventory reservation(s).", released);
        }
    }
}
