package com.revocart.payment.service;

import com.revocart.payment.client.OrderInternalClient;
import com.revocart.payment.client.RazorpayClient;
import com.revocart.payment.dto.request.CreatePaymentRequest;
import com.revocart.payment.dto.response.PurchasePaymentResponse;
import com.revocart.payment.exception.ApiException;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class PaymentOutboxIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @MockitoBean
    OrderInternalClient orderClient;
    @MockitoBean
    RazorpayClient razorpayClient;

    @Autowired
    PaymentService paymentService;
    @Autowired
    JdbcTemplate jdbc;

    private void stubOrder(UUID orderId, UUID userId) {
        when(orderClient.getOrder(orderId)).thenReturn(Map.of(
                "id", orderId.toString(),
                "orderNumber", "RC-ORD-TEST-" + orderId.toString().substring(0, 8),
                "userId", userId.toString(),
                "status", "PENDING_PAYMENT",
                "total", new BigDecimal("2360.00"),
                "currency", "INR"));
    }

    @Test
    void codPaymentWritesPaymentAndOutboxRowsTogether() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId);
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        PurchasePaymentResponse payment = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM purchase_payments WHERE id = ?", Integer.class, payment.id()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ?", Integer.class,
                payment.id().toString())).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'PaymentInitiated'",
                Integer.class, payment.id().toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'PaymentConfirmed'",
                Integer.class, payment.id().toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM payment_saga WHERE payment_id = ?", String.class, payment.id()))
                .isEqualTo("COMPLETED");
    }

    @Test
    void failedCodConfirmationMarksPaymentSagaAndWritesFailedOutbox() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId);
        doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_CONFIRMATION_FAILED",
                "Payment could not be confirmed against the order."))
                .when(orderClient).confirmOrderPayment(any(), any(), any(), any());
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key))
                .isInstanceOf(ApiException.class);

        UUID paymentId = jdbc.queryForObject(
                "SELECT id FROM purchase_payments WHERE user_id = ? AND order_id = ?", UUID.class, userId, orderId);
        assertThat(jdbc.queryForObject("SELECT status FROM purchase_payments WHERE id = ?", String.class, paymentId))
                .isEqualTo("FAILED");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'PaymentFailed'",
                Integer.class, paymentId.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'PaymentConfirmed'",
                Integer.class, paymentId.toString())).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM payment_saga WHERE payment_id = ?", String.class, paymentId))
                .isEqualTo("FAILED");
    }

    @Test
    void failedGatewayOrderMarksPaymentSagaAndWritesFailedOutbox() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId);
        when(razorpayClient.createOrder(any(), anyString(), anyString(), any()))
                .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                        "Payment gateway did not return an order reference."));
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "UPI"), key))
                .isInstanceOf(ApiException.class);

        UUID paymentId = jdbc.queryForObject(
                "SELECT id FROM purchase_payments WHERE user_id = ? AND order_id = ?", UUID.class, userId, orderId);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'PaymentFailed'",
                Integer.class, paymentId.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM payment_saga WHERE payment_id = ?", String.class, paymentId))
                .isEqualTo("FAILED");
    }
}