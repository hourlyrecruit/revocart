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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class CodPaymentIntegrationTest {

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

    private void stubOrder(UUID orderId, UUID userId, String orderNumber) {
        when(orderClient.getOrder(orderId)).thenReturn(Map.of(
                "id", orderId.toString(),
                "orderNumber", orderNumber,
                "userId", userId.toString(),
                "status", "PENDING_PAYMENT",
                "total", new BigDecimal("2360.00"),
                "currency", "INR"));
    }

    @Test
    void codPaymentPersistsAuditRowsAndReplaysWithIdempotencyKey() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId, "RC-ORD-TEST-COD-1");
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        // No outer transaction: the repository must open its own for the inserts and audit rows.
        PurchasePaymentResponse payment = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key);

        assertThat(payment.id()).isNotNull();
        assertThat(payment.paymentReference()).startsWith("RC-PAY-");
        assertThat(payment.orderId()).isEqualTo(orderId);
        assertThat(payment.userId()).isEqualTo(userId);
        assertThat(payment.method()).isEqualTo("COD");
        assertThat(payment.status()).isEqualTo("PENDING_COD");
        assertThat(payment.amount()).isEqualByComparingTo("2360.00");
        verify(orderClient).confirmOrderPayment(eq(orderId), eq(payment.id()),
                eq(payment.paymentReference()), eq(userId));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, idempotency_key FROM purchase_payments WHERE id = ?", payment.id());
        assertThat(row.get("status")).isEqualTo("PENDING_COD");
        assertThat(row.get("idempotency_key")).isEqualTo(key);
        Integer auditRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ?", Integer.class, payment.id());
        assertThat(auditRows).isEqualTo(2);
        Integer initiated = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'PAYMENT_INITIATED'",
                Integer.class, payment.id());
        Integer confirmed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'COD_PAYMENT_CONFIRMED'",
                Integer.class, payment.id());
        assertThat(initiated).isEqualTo(1);
        assertThat(confirmed).isEqualTo(1);

        PurchasePaymentResponse replay = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key);

        assertThat(replay.id()).isEqualTo(payment.id());
        verify(orderClient, times(1)).confirmOrderPayment(any(), any(), any(), any());
        Integer stored = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE user_id = ? AND idempotency_key = ?",
                Integer.class, userId, key);
        assertThat(stored).isEqualTo(1);
    }

    @Test
    void secondActivePaymentForSameOrderIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId, "RC-ORD-TEST-COD-2");

        paymentService.createPurchasePayment(userId, new CreatePaymentRequest(orderId, "COD"),
                "pay-key-" + UUID.randomUUID().toString().substring(0, 8));

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"),
                "pay-key-" + UUID.randomUUID().toString().substring(0, 8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_ALREADY_PAID");
        verify(orderClient, times(1)).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void failedCodConfirmationKeepsFailedPaymentAndAuditRows() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId, "RC-ORD-TEST-COD-3");
        doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_CONFIRMATION_FAILED",
                "Payment could not be confirmed against the order."))
                .when(orderClient).confirmOrderPayment(any(), any(), any(), any());
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_CONFIRMATION_FAILED");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT id, status, failure_reason, completed_at, idempotency_key FROM purchase_payments " +
                        "WHERE user_id = ? AND order_id = ?", userId, orderId);
        UUID paymentId = (UUID) row.get("id");
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("failure_reason")).isEqualTo("COD order confirmation failed.");
        assertThat(row.get("completed_at")).isNotNull();
        assertThat(row.get("idempotency_key")).isEqualTo(key);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ?", Integer.class, paymentId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'PAYMENT_FAILED'",
                Integer.class, paymentId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'COD_PAYMENT_CONFIRMED'",
                Integer.class, paymentId)).isZero();
    }

    @Test
    void failedGatewayOrderKeepsFailedPaymentAndAuditRows() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId, "RC-ORD-TEST-UPI-1");
        when(razorpayClient.createOrder(any(), anyString(), anyString(), any()))
                .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                        "Payment gateway did not return an order reference."));
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "UPI"), key))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_GATEWAY_ERROR");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT id, status, method, failure_reason, completed_at, idempotency_key FROM purchase_payments " +
                        "WHERE user_id = ? AND order_id = ?", userId, orderId);
        UUID paymentId = (UUID) row.get("id");
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("method")).isEqualTo("UPI");
        assertThat(row.get("failure_reason")).isEqualTo("Payment gateway order creation failed.");
        assertThat(row.get("completed_at")).isNotNull();
        assertThat(row.get("idempotency_key")).isEqualTo(key);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ?", Integer.class, paymentId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'PAYMENT_INITIATED'",
                Integer.class, paymentId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'PAYMENT_FAILED'",
                Integer.class, paymentId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'GATEWAY_ORDER_CREATED'",
                Integer.class, paymentId)).isZero();
    }

    @Test
    void failedPaymentCanBeRetriedWithSameIdempotencyKey() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stubOrder(orderId, userId, "RC-ORD-TEST-COD-4");
        doThrow(new ApiException(HttpStatus.BAD_GATEWAY, "ORDER_CONFIRMATION_FAILED",
                "Payment could not be confirmed against the order."))
                .doNothing()
                .when(orderClient).confirmOrderPayment(any(), any(), any(), any());
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_CONFIRMATION_FAILED");
        UUID failedId = jdbc.queryForObject(
                "SELECT id FROM purchase_payments WHERE user_id = ? AND order_id = ?", UUID.class, userId, orderId);

        PurchasePaymentResponse retried = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key);

        assertThat(retried.id()).isNotEqualTo(failedId);
        assertThat(retried.status()).isEqualTo("PENDING_COD");
        verify(orderClient, times(2)).confirmOrderPayment(any(), any(), any(), any());

        Map<String, Object> failedRow = jdbc.queryForMap(
                "SELECT status, idempotency_key FROM purchase_payments WHERE id = ?", failedId);
        assertThat(failedRow.get("status")).isEqualTo("FAILED");
        assertThat(failedRow.get("idempotency_key")).isEqualTo(key);
        Map<String, Object> retriedRow = jdbc.queryForMap(
                "SELECT status, idempotency_key FROM purchase_payments WHERE id = ?", retried.id());
        assertThat(retriedRow.get("status")).isEqualTo("PENDING_COD");
        assertThat(retriedRow.get("idempotency_key")).isEqualTo(key);

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'PAYMENT_FAILED'",
                Integer.class, failedId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_audit_logs WHERE payment_id = ? AND action = 'COD_PAYMENT_CONFIRMED'",
                Integer.class, retried.id())).isEqualTo(1);

        PurchasePaymentResponse replay = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), key);
        assertThat(replay.id()).isEqualTo(retried.id());
        verify(orderClient, times(2)).confirmOrderPayment(any(), any(), any(), any());
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE user_id = ? AND order_id = ?",
                Integer.class, userId, orderId)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_payments WHERE user_id = ? AND idempotency_key = ?",
                Integer.class, userId, key)).isEqualTo(2);
    }

    @Test
    void invalidOrderIdIsRejectedWhenOrderServiceReturnsNotFound() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(orderClient.getOrder(orderId)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                "Order was not found."));

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), "pay-key-" + UUID.randomUUID().toString().substring(0, 8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_NOT_FOUND");
        verify(orderClient, times(1)).getOrder(orderId);
        verify(orderClient, times(0)).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void orderNotEligibleForCodIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(orderClient.getOrder(orderId)).thenReturn(Map.of(
                "id", orderId.toString(),
                "orderNumber", "RC-ORD-TEST-NOT-PAYABLE",
                "userId", userId.toString(),
                "status", "CONFIRMED",
                "total", new BigDecimal("2360.00"),
                "currency", "INR"));

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), "pay-key-" + UUID.randomUUID().toString().substring(0, 8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_NOT_PAYABLE");
        verify(orderClient, times(0)).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void orderServiceUnavailableOrTimeoutPropagatesUnavailableError() {
        // OrderInternalClient converts both connection failures and read timeouts to this exception.
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(orderClient.getOrder(orderId)).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "ORDER_SERVICE_UNAVAILABLE", "Order service is currently unavailable."));

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), "pay-key-" + UUID.randomUUID().toString().substring(0, 8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_SERVICE_UNAVAILABLE");
    }

    @Test
    void orderServiceDownstreamErrorPropagatesServiceError() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        when(orderClient.getOrder(orderId)).thenThrow(new ApiException(HttpStatus.BAD_GATEWAY,
                "ORDER_SERVICE_ERROR", "Unable to load order details."));

        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "COD"), "pay-key-" + UUID.randomUUID().toString().substring(0, 8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("ORDER_SERVICE_ERROR");
    }

    @Test
    void duplicateIdempotencyKeyForDifferentOrderIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID firstOrderId = UUID.randomUUID();
        UUID secondOrderId = UUID.randomUUID();
        stubOrder(firstOrderId, userId, "RC-ORD-TEST-COD-DUP-1");
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);

        paymentService.createPurchasePayment(userId, new CreatePaymentRequest(firstOrderId, "COD"), key);

        stubOrder(secondOrderId, userId, "RC-ORD-TEST-COD-DUP-2");
        assertThatThrownBy(() -> paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(secondOrderId, "COD"), key))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("IDEMPOTENCY_KEY_REUSED");
        verify(orderClient, times(1)).confirmOrderPayment(any(), any(), any(), any());
    }
}

