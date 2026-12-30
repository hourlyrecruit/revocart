package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.ProductConfigRequest;
import com.revocart.inventoryrefurb.dto.request.QuantityReceiptRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationItemRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationRequest;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class InventoryOutboxIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    InventoryStockService inventoryStockService;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void reservationWritesOutboxRowInSameTransaction() {
        UUID productId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        inventoryStockService.configureProduct(productId, new ProductConfigRequest("QUANTITY", 5));
        inventoryStockService.receiveQuantityStock(actorId, new QuantityReceiptRequest(
                null, null, null, productId, null, null, 10, BigDecimal.ONE, "INR", null));

        String reference = "RES-OUTBOX-" + UUID.randomUUID().toString().substring(0, 8);
        ReservationResponse reservation = inventoryStockService.reserve(new ReservationRequest(
                reference, "CHECKOUT", UUID.randomUUID(), UUID.randomUUID(), null, null,
                List.of(new ReservationItemRequest(productId, null, 2, null))));

        assertThat(reservation.status()).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReservationCreated'",
                Integer.class, reference)).isEqualTo(1);

        inventoryStockService.releaseReservation(reference, "Test release", actorId);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReservationReleased'",
                Integer.class, reference)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM inventory_reservations WHERE reservation_reference = ?", String.class, reference))
                .isEqualTo("RELEASED");
    }
}