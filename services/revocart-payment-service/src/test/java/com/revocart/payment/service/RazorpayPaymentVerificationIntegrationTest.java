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

    private void stubOrder(UUID orderId, UUID userId, String orderNumber) {
        when(orderClient.getOrder(orderId)).thenReturn(Map.of(
                "id", orderId.toString(),
                "orderNumber", orderNumber,
                "userId", userId.toString(),
                "status", "PENDING_PAYMENT",
                "total", new BigDecimal("2360.00"),
                "currency", "INR"));
    }

    private PurchasePaymentResponse createOnlinePayment(UUID userId, UUID orderId) {
        stubOrder(orderId, userId, "RC-ORD-TEST-UPI-1");
        when(razorpayClient.createOrder(any(), anyString(), anyString(), any()))
                .thenReturn(Map.of("id", "order_rzp_1"));
        String key = "pay-key-" + UUID.randomUUID().toString().substring(0, 8);
        return paymentService.createPurchasePayment(userId, new CreatePaymentRequest(orderId, "UPI"), key);
    }

    @Test
    void successfulOnlineVerificationConfirmsPayment() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 236000,
                "currency", "INR",
                "status", "captured",
                "captured", true));

        PurchasePaymentResponse verified = paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1"));

        assertThat(verified.status()).isEqualTo("SUCCESS");
        verify(orderClient).confirmOrderPayment(eq(orderId), eq(payment.id()),
                eq(payment.paymentReference()), eq(userId));
    }

    @Test
    void invalidSignatureIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_bad")).thenReturn(false);

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_bad")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_SIGNATURE_INVALID");
    }

    @Test
    void wrongRazorpayOrderIdIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_wrong", "pay_rzp_1", "sig_1")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_ORDER_MISMATCH");
    }

    @Test
    void amountMismatchIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 100000,
                "currency", "INR",
                "status", "captured",
                "captured", true));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_AMOUNT_MISMATCH");
    }

    @Test
    void currencyMismatchIsRejected() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 236000,
                "currency", "USD",
                "status", "captured",
                "captured", true));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_CURRENCY_MISMATCH");
    }

    @Test
    void authorizedButUncapturedPaymentIsNotTreatedAsCaptured() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 236000,
                "currency", "INR",
                "status", "authorized",
                "captured", false));

        assertThatThrownBy(() -> paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getCode())
                .isEqualTo("PAYMENT_NOT_CAPTURED");
    }

    @Test
    void capturedPaymentIsConfirmed() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 236000,
                "currency", "INR",
                "status", "captured",
                "captured", true));

        PurchasePaymentResponse verified = paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1"));

        assertThat(verified.status()).isEqualTo("SUCCESS");
    }

    @Test
    void paymentConfirmationRetryDoesNotReconfirmOrder() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1",
                "order_id", "order_rzp_1",
                "amount", 236000,
                "currency", "INR",
                "status", "captured",
                "captured", true));

        paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1"));
        // second call: payment already SUCCESS, returns without re-confirming
        PurchasePaymentResponse replay = paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1"));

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
        String body = "{\"id\":\"evt_dup\",\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_x\",\"order_id\":\"order_x\",\"notes\":{}}}}}";
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> first = paymentService.handleRazorpayWebhook(body, "sig");
        Map<String, Object> second = paymentService.handleRazorpayWebhook(body, "sig");

        assertThat(first.get("status")).isIn("PROCESSED", "IGNORED");
        assertThat(second.get("status")).isEqualTo("DUPLICATE");
    }

    @Test
    void webhookPaymentFailedMarksPaymentFailed() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        // move payment to PROCESSING already; send payment.failed webhook
        String body = String.format(
                "{\"id\":\"evt_fail_%s\",\"event\":\"payment.failed\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_rzp_1\",\"order_id\":\"order_rzp_1\",\"error_description\":\"Bank declined\",\"notes\":{\"paymentId\":\"%s\"}}}}}",
                UUID.randomUUID(), payment.id());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> result = paymentService.handleRazorpayWebhook(body, "sig");
        assertThat(result.get("status")).isEqualTo("PROCESSED");
        assertThat(result.get("outcome")).isEqualTo("PAYMENT_FAILED");

        PurchasePaymentResponse reloaded = paymentService.getPurchaseOwn(userId, payment.id());
        assertThat(reloaded.status()).isEqualTo("FAILED");
    }

    @Test
    void refundEventProcessingCompletesRefund() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PurchasePaymentResponse payment = createOnlinePayment(userId, orderId);

        // verify payment success first
        when(razorpayClient.verifyCheckoutSignature("order_rzp_1", "pay_rzp_1", "sig_1")).thenReturn(true);
        when(razorpayClient.fetchPayment("pay_rzp_1")).thenReturn(Map.of(
                "id", "pay_rzp_1", "order_id", "order_rzp_1", "amount", 236000,
                "currency", "INR", "status", "captured", "captured", true));
        paymentService.verifyPurchasePayment(userId, payment.id(),
                new VerifyPaymentRequest("order_rzp_1", "pay_rzp_1", "sig_1"));

        // create refund
        when(razorpayClient.createRefund(eq("pay_rzp_1"), any(), anyString(), anyString()))
                .thenReturn(Map.of("id", "rfnd_1", "status", "processed"));
        RefundResponse refund = paymentService.createRefund(userId, payment.id(),
                new CreateRefundRequest(new BigDecimal("100.00"), "test", null));
        assertThat(refund.status()).isIn("PROCESSING", "COMPLETED");

        // webhook refund.processed
        String body = String.format(
                "{\"id\":\"evt_refund_%s\",\"event\":\"refund.processed\",\"payload\":{\"refund\":{\"entity\":{\"id\":\"rfnd_1\",\"payment_id\":\"pay_rzp_1\",\"status\":\"processed\"}}}}",
                UUID.randomUUID());
        when(razorpayClient.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        Map<String, Object> result = paymentService.handleRazorpayWebhook(body, "sig");
        assertThat(result.get("status")).isEqualTo("PROCESSED");
        assertThat(result.get("outcome")).isEqualTo("REFUND_UPDATED");

        // verify refund completed in DB
        Integer completed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_refunds WHERE id = ? AND status = 'COMPLETED'",
                Integer.class, refund.id());
        assertThat(completed).isEqualTo(1);
    }
}