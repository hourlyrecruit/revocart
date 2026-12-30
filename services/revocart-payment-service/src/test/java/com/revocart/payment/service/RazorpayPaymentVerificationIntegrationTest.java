package com.revocart.payment.service;

import com.revocart.payment.client.OrderInternalClient;
import com.revocart.payment.client.RazorpayClient;
import com.revocart.payment.dto.request.CreatePaymentRequest;
import com.revocart.payment.dto.request.CreateRefundRequest;
import com.revocart.payment.dto.request.VerifyPaymentRequest;
import com.revocart.payment.dto.response.PurchasePaymentResponse;
import com.revocart.payment.dto.response.RefundResponse;
import com.revocart.payment.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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
class RazorpayPaymentVerificationIntegrationTest {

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

    private record OnlinePayment(UUID userId, UUID orderId, PurchasePaymentResponse payment,
                                 String razorpayOrderId, String razorpayPaymentId, String signature) {
    }

    private OnlinePayment createOnlinePayment() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String razorpayOrderId = "order_" + suffix;
        String razorpayPaymentId = "pay_" + suffix;
        String signature = "sig_" + suffix;
        when(orderClient.getOrder(orderId)).thenReturn(Map.of(
                "id", orderId.toString(),
                "orderNumber", "RC-ORD-TEST-UPI-" + suffix,
                "userId", userId.toString(),
                "status", "PENDING_PAYMENT",
                "total", new BigDecimal("2360.00"),
                "currency", "INR"));
        when(razorpayClient.createOrder(any(), anyString(), anyString(), any()))
                .thenReturn(Map.of("id", razorpayOrderId));
        String key = "pay-key-" + suffix;
        PurchasePaymentResponse payment = paymentService.createPurchasePayment(userId,
                new CreatePaymentRequest(orderId, "UPI"), key);
        return new OnlinePayment(userId, orderId, payment, razorpayOrderId, razorpayPaymentId, signature);
    }

    private static Map<String, Object> gatewayPayment(String orderId, String paymentId, int amount,
                                                      String currency, String status, boolean captured) {
        return Map.of(
                "id", paymentId,
                "order_id", orderId,
                "amount", amount,
                "currency", currency,
                "status", status,
                "captured", captured,
                "method", "card");
    }

    private void stubSignature(OnlinePayment ctx) {
        when(razorpayClient.verifyCheckoutSignature(ctx.razorpayOrderId(), ctx.razorpayPaymentId(),
                ctx.signature())).thenReturn(true);
    }

    @Test
    void successfulOnlineVerificationConfirmsPayment() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR", "captured", true));

        PurchasePaymentResponse verified = paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature()));

        assertThat(verified.status()).isEqualTo("SUCCESS");
        assertThat(verified.method()).isEqualTo("CARD");
        verify(orderClient).confirmOrderPayment(eq(ctx.orderId()), eq(ctx.payment().id()),
                eq(ctx.payment().paymentReference()), eq(ctx.userId()));
    }

    @Test
    void invalidSignatureIsRejected() {
        OnlinePayment ctx = createOnlinePayment();

        when(razorpayClient.verifyCheckoutSignature(ctx.razorpayOrderId(), ctx.razorpayPaymentId(),
                "sig_bad_" + ctx.signature())).thenReturn(false);

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), "sig_bad_" + ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_SIGNATURE_INVALID");
    }

    @Test
    void wrongRazorpayOrderIdIsRejected() {
        OnlinePayment ctx = createOnlinePayment();

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest("order_wrong_" + ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_ORDER_MISMATCH");
    }

    @Test
    void amountMismatchIsRejected() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 100000, "INR", "captured", true));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_AMOUNT_MISMATCH");
    }

    @Test
    void currencyMismatchIsRejected() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "USD", "captured", true));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_CURRENCY_MISMATCH");
    }

    @Test
    void authorizedButUncapturedPaymentIsNotTreatedAsCaptured() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR", "authorized", false));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_NOT_CAPTURED");
    }

    @Test
    void gatewayOrderMismatchIsRejected() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment("order_other_" + ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR",
                        "captured", true));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_GATEWAY_ORDER_MISMATCH");
    }

    @Test
    void failedGatewayStatusIsRejected() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR", "failed", false));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_NOT_CAPTURED");
    }

    @Test
    void paymentConfirmationRetryDoesNotReconfirmOrder() {
        OnlinePayment ctx = createOnlinePayment();
        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR", "captured", true));

        paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature()));
        // second call: payment already SUCCESS, returns without re-confirming
        PurchasePaymentResponse replay = paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature()));

        assertThat(replay.status()).isEqualTo("SUCCESS");
        verify(orderClient, org.mockito.Mockito.times(1)).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void invalidWebhookSignatureIsRejected() {
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> paymentService.handleRazorpayWebhook("{\"id\":\"evt_x\",\"event\":\"payment.captured\"}", "bad_sig"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("WEBHOOK_SIGNATURE_INVALID");
    }

    @Test
    void duplicateWebhookEventIsIgnored() {
        String eventId = "evt_dup_" + UUID.randomUUID();
        String body = "{\"id\":\"" + eventId + "\",\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_x\",\"order_id\":\"order_x\",\"notes\":{}}}}}";
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> first = paymentService.handleRazorpayWebhook(body, "sig");
        Map<String, Object> second = paymentService.handleRazorpayWebhook(body, "sig");

        assertThat(first.get("status")).isEqualTo("PROCESSED");
        assertThat(first.get("outcome")).isEqualTo("IGNORED");
        assertThat(second.get("status")).isEqualTo("DUPLICATE");
    }

    @Test
    void webhookMissingEventIdIsRejected() {
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        assertThatThrownBy(() -> paymentService.handleRazorpayWebhook(
                "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{}}}}", "sig"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("WEBHOOK_EVENT_ID_MISSING");
    }

    @Test
    void webhookPaymentFailedMarksPaymentFailed() {
        OnlinePayment ctx = createOnlinePayment();

        String eventId = "evt_fail_" + UUID.randomUUID();
        String body = String.format(
                "{\"id\":\"%s\",\"event\":\"payment.failed\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"%s\",\"order_id\":\"%s\",\"error_description\":\"Bank declined\",\"notes\":{\"paymentId\":\"%s\"}}}}}",
                eventId, ctx.razorpayPaymentId(), ctx.razorpayOrderId(), ctx.payment().id());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> result = paymentService.handleRazorpayWebhook(body, "sig");
        assertThat(result.get("status")).isEqualTo("PROCESSED");
        assertThat(result.get("outcome")).isEqualTo("PAYMENT_FAILED");

        PurchasePaymentResponse reloaded = paymentService.getPurchaseOwn(ctx.userId(), ctx.payment().id());
        assertThat(reloaded.status()).isEqualTo("FAILED");
    }

    @Test
    void refundEventProcessingCompletesRefund() {
        OnlinePayment ctx = createOnlinePayment();

        stubSignature(ctx);
        when(razorpayClient.fetchPayment(ctx.razorpayPaymentId())).thenReturn(
                gatewayPayment(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), 236000, "INR", "captured", true));
        paymentService.verifyPurchasePayment(ctx.userId(), ctx.payment().id(),
                new VerifyPaymentRequest(ctx.razorpayOrderId(), ctx.razorpayPaymentId(), ctx.signature()));

        String refundSuffix = UUID.randomUUID().toString().substring(0, 8);
        String refundId = "rfnd_" + refundSuffix;
        when(razorpayClient.createRefund(eq(ctx.razorpayPaymentId()), any(), anyString(), anyString()))
                .thenReturn(Map.of("id", refundId, "status", "processed"));
        RefundResponse refund = paymentService.createRefund(ctx.userId(), ctx.payment().id(),
                new CreateRefundRequest(new BigDecimal("100.00"), "test", null));
        assertThat(refund.status()).isIn("PROCESSING", "COMPLETED");

        String eventId = "evt_refund_" + UUID.randomUUID();
        String body = String.format(
                "{\"id\":\"%s\",\"event\":\"refund.processed\",\"payload\":{\"refund\":{\"entity\":{\"id\":\"%s\",\"payment_id\":\"%s\",\"status\":\"processed\"}}}}",
                eventId, refundId, ctx.razorpayPaymentId());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> result = paymentService.handleRazorpayWebhook(body, "sig");
        assertThat(result.get("status")).isEqualTo("PROCESSED");
        assertThat(result.get("outcome")).isEqualTo("REFUND_UPDATED");

        Integer completed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_refunds WHERE id = ? AND status = 'COMPLETED'",
                Integer.class, refund.id());
        assertThat(completed).isEqualTo(1);
        Integer refundOutbox = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE event_type = 'RefundCompleted' AND aggregate_id = ?",
                Integer.class, refund.id().toString());
        assertThat(refundOutbox).isEqualTo(1);
    }

    @Test
    void failedWebhookEventRowCanBeRetriedSuccessfully() {
        OnlinePayment ctx = createOnlinePayment();
        String eventId = "evt_retry_row_" + UUID.randomUUID();
        String body = String.format(
                "{\"id\":\"%s\",\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"%s\",\"order_id\":\"%s\",\"notes\":{\"paymentId\":\"%s\"}}}}}",
                eventId, ctx.razorpayPaymentId(), ctx.razorpayOrderId(), ctx.payment().id());
        jdbc.update("INSERT INTO payment_webhook_events (id, provider, event_id, event_type, payload, "
                        + "signature_verified, processing_status, received_at) "
                        + "VALUES (?, 'RAZORPAY', ?, 'payment.captured', ?, TRUE, 'FAILED', NOW())",
                UUID.randomUUID(), eventId, body);
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> result = paymentService.handleRazorpayWebhook(body, "sig");

        assertThat(result.get("status")).isEqualTo("PROCESSED");
        assertThat(result.get("outcome")).isEqualTo("PAYMENT_CONFIRMED");
        assertThat(paymentService.getPurchaseOwn(ctx.userId(), ctx.payment().id()).status()).isEqualTo("SUCCESS");
        String storedStatus = jdbc.queryForObject(
                "SELECT processing_status FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                String.class, eventId);
        assertThat(storedStatus).isEqualTo("PAYMENT_CONFIRMED");
    }

    @Test
    void failedWebhookProcessingCanBeRetriedAndThenSucceeds() {
        OnlinePayment ctx = createOnlinePayment();
        String eventId = "evt_retry_fail_" + UUID.randomUUID();
        String body = String.format(
                "{\"id\":\"%s\",\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"%s\",\"order_id\":\"%s\",\"notes\":{\"paymentId\":\"%s\"}}}}}",
                eventId, ctx.razorpayPaymentId(), ctx.razorpayOrderId(), ctx.payment().id());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);
        doThrow(new RuntimeException("order service down"))
                .doNothing()
                .when(orderClient).confirmOrderPayment(any(), any(), any(), any());

        assertThatThrownBy(() -> paymentService.handleRazorpayWebhook(body, "sig"))
                .isInstanceOf(RuntimeException.class);
        assertThat(paymentService.getPurchaseOwn(ctx.userId(), ctx.payment().id()).status()).isEqualTo("PROCESSING");

        Map<String, Object> retry = paymentService.handleRazorpayWebhook(body, "sig");

        assertThat(retry.get("status")).isEqualTo("PROCESSED");
        assertThat(retry.get("outcome")).isEqualTo("PAYMENT_CONFIRMED");
        assertThat(paymentService.getPurchaseOwn(ctx.userId(), ctx.payment().id()).status()).isEqualTo("SUCCESS");
        verify(orderClient, times(2)).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void duplicateProcessedEventIsIgnoredWithoutSecondConfirmation() {
        OnlinePayment ctx = createOnlinePayment();
        String eventId = "evt_dup_proc_" + UUID.randomUUID();
        String body = String.format(
                "{\"id\":\"%s\",\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"%s\",\"order_id\":\"%s\",\"notes\":{\"paymentId\":\"%s\"}}}}}",
                eventId, ctx.razorpayPaymentId(), ctx.razorpayOrderId(), ctx.payment().id());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> first = paymentService.handleRazorpayWebhook(body, "sig");
        Map<String, Object> second = paymentService.handleRazorpayWebhook(body, "sig");

        assertThat(first.get("status")).isEqualTo("PROCESSED");
        assertThat(first.get("outcome")).isEqualTo("PAYMENT_CONFIRMED");
        assertThat(second.get("status")).isEqualTo("DUPLICATE");
        assertThat(second.get("eventId")).isEqualTo(eventId);
        assertThat(paymentService.getPurchaseOwn(ctx.userId(), ctx.payment().id()).status()).isEqualTo("SUCCESS");
        verify(orderClient, times(1)).confirmOrderPayment(any(), any(), any(), any());
    }
}