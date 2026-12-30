package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.client.OrderInternalClient;
import com.revocart.supportnotification.client.PaymentInternalClient;
import com.revocart.supportnotification.dto.request.CreateReturnRequest;
import com.revocart.supportnotification.dto.request.DecisionRequest;
import com.revocart.supportnotification.dto.request.InspectionRequest;
import com.revocart.supportnotification.dto.request.ReturnItemRequest;
import com.revocart.supportnotification.dto.request.ReturnPolicyRequest;
import com.revocart.supportnotification.exception.ApiException;
import com.revocart.supportnotification.service.ReturnsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class ReturnsRefundOutboxIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @MockitoBean
    OrderInternalClient orderClient;

    @MockitoBean
    PaymentInternalClient paymentClient;

    @Autowired
    ReturnsService returnsService;

    @Autowired
    JdbcTemplate jdbc;

    private static final UUID CATEGORY_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    private UUID setupPolicy(UUID actorId) {
        returnsService.createPolicy(actorId, new ReturnPolicyRequest(
                CATEGORY_ID, "2020-01-01", null, 30, true, true, BigDecimal.ZERO, "Test policy"));
        return CATEGORY_ID;
    }

    private Map<String, Object> stubOrder(UUID orderId, UUID userId, UUID orderItemId, UUID productId) {
        Map<String, Object> item = Map.of(
                "id", orderItemId.toString(),
                "productId", productId.toString(),
                "quantity", 2,
                "lineTotal", new BigDecimal("100.00"),
                "category", "Electronics");
        Map<String, Object> order = Map.of(
                "id", orderId.toString(),
                "orderNumber", "RC-ORD-" + orderId.toString().substring(0, 8),
                "userId", userId.toString(),
                "status", "DELIVERED",
                "createdAt", Instant.now().toString(),
                "items", List.of(item));
        when(orderClient.getOrder(orderId)).thenReturn(order);
        return order;
    }

    private UUID createApprovedReturn(UUID userId, UUID actorId, UUID orderId, UUID orderItemId, UUID productId) {
        setupPolicy(actorId);
        stubOrder(orderId, userId, orderItemId, productId);
        var created = returnsService.createReturn(userId, new CreateReturnRequest(
                orderId, "STORE_HANDOVER", null, "Defective", List.of(
                        new ReturnItemRequest(orderItemId, productId, CATEGORY_ID, 1))));
        UUID returnId = created.id();
        returnsService.markReceived(actorId, returnId, "received");
        returnsService.inspect(actorId, returnId, new InspectionRequest("PASSED", "ok"));
        returnsService.decide(actorId, returnId, new DecisionRequest("APPROVE", null));
        return returnId;
    }

    @Test
    void refundSuccessWritesReturnRefundAndOutboxRows() {
        UUID userId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID orderItemId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID returnId = createApprovedReturn(userId, actorId, orderId, orderItemId, productId);

        when(paymentClient.createRefund(any(), any(), any(), anyString(), anyString(), any()))
                .thenReturn(Map.of(
                        "paymentId", UUID.randomUUID().toString(),
                        "id", UUID.randomUUID().toString(),
                        "refundReference", "RC-REF-TEST",
                        "status", "COMPLETED"));

        var result = returnsService.processRefund(actorId, returnId);

        assertThat(result.status()).isIn("COMPLETED", "REFUND_PROCESSING");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM return_refunds WHERE return_id = ?", Integer.class, returnId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_refunds WHERE return_id = ?", String.class, returnId))
                .isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ?", Integer.class,
                returnId.toString())).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReturnRefunded'",
                Integer.class, returnId.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_saga WHERE return_id = ?", String.class, returnId))
                .isEqualTo("COMPLETED");
    }

    @Test
    void refundCompletedEventCompletesReturnAndReturnRefund() {
        UUID userId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID orderItemId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID returnId = createApprovedReturn(userId, actorId, orderId, orderItemId, productId);
        UUID paymentId = UUID.randomUUID();
        UUID refundId = UUID.randomUUID();

        when(paymentClient.createRefund(any(), any(), any(), anyString(), anyString(), any()))
                .thenReturn(Map.of(
                        "paymentId", paymentId.toString(),
                        "id", refundId.toString(),
                        "refundReference", "RC-REF-TEST",
                        "status", "PROCESSING"));

        var processing = returnsService.processRefund(actorId, returnId);
        assertThat(processing.status()).isEqualTo("REFUND_PROCESSING");

        assertThat(returnsService.applyPaymentRefundCompleted(refundId)).isTrue();

        assertThat(jdbc.queryForObject(
                "SELECT status FROM returns WHERE id = ?", String.class, returnId))
                .isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_refunds WHERE return_id = ?", String.class, returnId))
                .isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject(
                "SELECT completed_at FROM return_refunds WHERE return_id = ?", java.sql.Timestamp.class, returnId))
                .isNotNull();
        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_saga WHERE return_id = ?", String.class, returnId))
                .isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReturnRefunded'",
                Integer.class, returnId.toString())).isEqualTo(1);

        assertThat(returnsService.applyPaymentRefundCompleted(refundId)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReturnRefunded'",
                Integer.class, returnId.toString())).isEqualTo(1);
    }

    @Test
    void failedRefundMarksReturnRefundFailedAndWritesFailedOutbox() {
        UUID userId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID orderItemId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID returnId = createApprovedReturn(userId, actorId, orderId, orderItemId, productId);

        doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "REFUND_SERVICE_ERROR", "Payment service could not initiate the refund."))
                .when(paymentClient).createRefund(any(), any(), any(), anyString(), anyString(), any());

        assertThatThrownBy(() -> returnsService.processRefund(actorId, returnId))
                .isInstanceOf(ApiException.class);

        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_refunds WHERE return_id = ?", String.class, returnId))
                .isEqualTo("FAILED");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'ReturnRefundFailed'",
                Integer.class, returnId.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM return_saga WHERE return_id = ?", String.class, returnId))
                .isEqualTo("FAILED");
    }
}
