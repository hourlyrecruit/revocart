package com.revocart.payment.controller;

import com.revocart.payment.client.OrderInternalClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Posts real HTTP requests to the Razorpay webhook endpoint with a locally computed
 * HMAC-SHA256 signature. RazorpayClient is not mocked, so the real signature
 * verification code runs. No Razorpay API call is possible: the base URL points to
 * an unroutable local address and the order client is mocked.
 */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "revocart.razorpay.key-id=rzp_test_local_dummy",
        "revocart.razorpay.key-secret=local-dummy-key-secret",
        "revocart.razorpay.webhook-secret=" + RazorpayWebhookSignatureIntegrationTest.WEBHOOK_SECRET,
        "revocart.razorpay.base-url=http://127.0.0.1:1"
})
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@AutoConfigureMockMvc
class RazorpayWebhookSignatureIntegrationTest {

    static final String WEBHOOK_SECRET = "local-test-webhook-secret-not-real";
    private static final String WEBHOOK_PATH = "/api/v1/webhooks/payments/razorpay";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @MockitoBean
    OrderInternalClient orderClient;

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    private static String hmacHex(String body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot compute test signature", ex);
        }
    }

    private static String paymentEventBody(String eventType, String eventId, UUID paymentId,
                                           String gatewayOrderId, String gatewayPaymentId, String method) {
        String methodField = method == null ? "" : ",\"method\":\"" + method + "\"";
        String errorField = "payment.failed".equals(eventType)
                ? ",\"error_description\":\"Test failure\"" : "";
        return """
                {"id":"%s","event":"%s","payload":{"payment":{"entity":{"id":"%s","order_id":"%s","notes":{"paymentId":"%s"}%s%s}}}}"""
                .formatted(eventId, eventType, gatewayPaymentId, gatewayOrderId, paymentId, methodField, errorField);
    }

    private void insertProcessingPayment(UUID paymentId, UUID orderId, UUID userId, String gatewayOrderId) {
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId, "UPI");
    }

    private void insertProcessingPayment(UUID paymentId, UUID orderId, UUID userId, String gatewayOrderId,
                                         String method) {
        jdbc.update("""
                INSERT INTO purchase_payments (id, payment_reference, order_id, order_number, user_id, amount, currency,
                                               method, status, gateway_order_id, created_at)
                VALUES (?, ?, ?, ?, ?, 2360.00, 'INR', ?, 'PROCESSING', ?, NOW())
                """,
                paymentId,
                "RC-PAY-TEST-" + paymentId.toString().substring(0, 8),
                orderId,
                "RC-ORD-TEST-" + orderId.toString().substring(0, 8),
                userId,
                method,
                gatewayOrderId);
    }

    @Test
    void validSignatureIsAcceptedAndConfirmsPayment() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String gatewayOrderId = "order_test_" + suffix;
        String gatewayPaymentId = "pay_test_" + suffix;
        String eventId = "evt_test_valid_" + suffix;
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId);
        String body = paymentEventBody("payment.captured", eventId, paymentId, gatewayOrderId, gatewayPaymentId, null);
        String signature = hmacHex(body, WEBHOOK_SECRET);

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.eventId").value(eventId))
                .andExpect(jsonPath("$.outcome").value("PAYMENT_CONFIRMED"));

        String paymentStatus = jdbc.queryForObject(
                "SELECT status FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(paymentStatus).isEqualTo("SUCCESS");

        String storedStatus = jdbc.queryForObject(
                "SELECT processing_status FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                String.class, eventId);
        assertThat(storedStatus).isEqualTo("PAYMENT_CONFIRMED");

        Boolean signatureVerified = jdbc.queryForObject(
                "SELECT signature_verified FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                Boolean.class, eventId);
        assertThat(signatureVerified).isTrue();

        verify(orderClient, times(1)).confirmOrderPayment(orderId, paymentId,
                "RC-PAY-TEST-" + paymentId.toString().substring(0, 8), userId);
    }

    @Test
    void capturedWebhookSyncsPaymentMethodFromGateway() throws Exception {
        String[][] mappings = {
                {"card", "CARD"},
                {"upi", "UPI"},
                {"netbanking", "NETBANKING"},
                {"wallet", "WALLET"}
        };
        for (String[] mapping : mappings) {
            assertCapturedWebhookStoresMethod(mapping[0], mapping[1]);
        }
    }

    private void assertCapturedWebhookStoresMethod(String gatewayMethod, String expectedMethod) throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String gatewayOrderId = "order_test_" + suffix;
        String gatewayPaymentId = "pay_test_" + suffix;
        String eventId = "evt_test_method_" + suffix;
        String initialMethod = "UPI".equals(expectedMethod) ? "CARD" : "UPI";
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId, initialMethod);
        String body = paymentEventBody("payment.captured", eventId, paymentId, gatewayOrderId,
                gatewayPaymentId, gatewayMethod);
        String signature = hmacHex(body, WEBHOOK_SECRET);

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.outcome").value("PAYMENT_CONFIRMED"));

        String storedMethod = jdbc.queryForObject(
                "SELECT method FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(storedMethod).isEqualTo(expectedMethod);
        String paymentStatus = jdbc.queryForObject(
                "SELECT status FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(paymentStatus).isEqualTo("SUCCESS");
    }

    @Test
    void failedWebhookSyncsPaymentMethodFromGateway() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String gatewayOrderId = "order_test_" + suffix;
        String gatewayPaymentId = "pay_test_" + suffix;
        String eventId = "evt_test_failed_" + suffix;
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId);
        String body = paymentEventBody("payment.failed", eventId, paymentId, gatewayOrderId,
                gatewayPaymentId, "wallet");
        String signature = hmacHex(body, WEBHOOK_SECRET);

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.outcome").value("PAYMENT_FAILED"));

        String storedMethod = jdbc.queryForObject(
                "SELECT method FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(storedMethod).isEqualTo("WALLET");
        String paymentStatus = jdbc.queryForObject(
                "SELECT status FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(paymentStatus).isEqualTo("FAILED");
    }

    @Test
    void invalidSignatureIsRejectedAndNothingIsStoredOrChanged() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String gatewayOrderId = "order_test_" + suffix;
        String gatewayPaymentId = "pay_test_" + suffix;
        String eventId = "evt_test_invalid_" + suffix;
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId);
        String body = paymentEventBody("payment.captured", eventId, paymentId, gatewayOrderId, gatewayPaymentId, null);
        String wrongSignature = hmacHex(body, "wrong-webhook-secret");

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", wrongSignature)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("WEBHOOK_SIGNATURE_INVALID"));

        Integer events = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                Integer.class, eventId);
        assertThat(events).isZero();
        String paymentStatus = jdbc.queryForObject(
                "SELECT status FROM purchase_payments WHERE id = ?", String.class, paymentId);
        assertThat(paymentStatus).isEqualTo("PROCESSING");
        verify(orderClient, never()).confirmOrderPayment(any(), any(), any(), any());
    }

    @Test
    void missingSignatureIsRejected() throws Exception {
        String eventId = "evt_test_missing_" + UUID.randomUUID().toString().substring(0, 8);
        String body = paymentEventBody("payment.captured", eventId, UUID.randomUUID(),
                "order_test_missing", "pay_test_missing", null);

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("WEBHOOK_SIGNATURE_INVALID"));

        Integer events = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                Integer.class, eventId);
        assertThat(events).isZero();
    }

    @Test
    void duplicateValidDeliveryIsIgnored() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String gatewayOrderId = "order_test_" + suffix;
        String gatewayPaymentId = "pay_test_" + suffix;
        String eventId = "evt_test_dup_" + suffix;
        insertProcessingPayment(paymentId, orderId, userId, gatewayOrderId);
        String body = paymentEventBody("payment.captured", eventId, paymentId, gatewayOrderId, gatewayPaymentId, null);
        String signature = hmacHex(body, WEBHOOK_SECRET);

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.outcome").value("PAYMENT_CONFIRMED"));

        mockMvc.perform(post(WEBHOOK_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE"))
                .andExpect(jsonPath("$.eventId").value(eventId));

        Integer events = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider = 'RAZORPAY' AND event_id = ?",
                Integer.class, eventId);
        assertThat(events).isEqualTo(1);
        verify(orderClient, times(1)).confirmOrderPayment(any(), any(), any(), any());
    }
}
