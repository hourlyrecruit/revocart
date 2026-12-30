package com.revocart.payment.client;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.payment.config.RazorpayProperties;
import com.revocart.payment.exception.ApiException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class RazorpayClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {
    };

    private final RazorpayProperties properties;
    private final RestClient client;

    public RazorpayClient(RazorpayProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        this.client = RevocartRestClients.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public String keyId() {
        return properties.getKeyId();
    }

    public Map<String, Object> createOrder(BigDecimal amount, String currency, String receipt, Map<String, String> notes) {
        requireKeys();
        long amountPaise = amount.setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).longValueExact();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountPaise);
        body.put("currency", currency);
        body.put("receipt", receipt);
        body.put("notes", notes);
        try {
            Map<String, Object> response = client.post()
                    .uri("/orders")
                    .headers(h -> h.setBasicAuth(properties.getKeyId(), properties.getKeySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(MAP_TYPE);
            if (response == null || response.get("id") == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                        "Payment gateway did not return an order reference.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translate(ex, "create order");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_UNAVAILABLE",
                    "Payment gateway is currently unavailable.");
        }
    }

    public Map<String, Object> createRefund(String gatewayPaymentId, BigDecimal amount, String reason,
                                            String refundReference) {
        requireKeys();
        long amountPaise = amount.setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).longValueExact();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountPaise);
        body.put("speed", "normal");
        Map<String, String> notes = new LinkedHashMap<>();
        notes.put("refundReference", refundReference);
        if (reason != null && !reason.isBlank()) {
            notes.put("reason", reason.trim());
        }
        body.put("notes", notes);
        try {
            Map<String, Object> response = client.post()
                    .uri("/payments/{paymentId}/refund", gatewayPaymentId)
                    .headers(h -> h.setBasicAuth(properties.getKeyId(), properties.getKeySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(MAP_TYPE);
            if (response == null || response.get("id") == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                        "Payment gateway did not return a refund reference.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translate(ex, "create refund");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_UNAVAILABLE",
                    "Payment gateway is currently unavailable.");
        }
    }

    public boolean verifyCheckoutSignature(String gatewayOrderId, String gatewayPaymentId, String signature) {
        if (isBlank(properties.getKeySecret())) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED",
                    "Online payment gateway credentials are not configured.");
        }
        if (isBlank(gatewayOrderId) || isBlank(gatewayPaymentId) || isBlank(signature)) {
            return false;
        }
        String expected = hmacHex(gatewayOrderId + "|" + gatewayPaymentId, properties.getKeySecret());
        return constantTimeEquals(expected, signature.trim());
    }

    public boolean verifyWebhookSignature(String rawBody, String signature) {
        if (isBlank(properties.getWebhookSecret())) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_WEBHOOK_NOT_CONFIGURED",
                    "Payment webhook secret is not configured.");
        }
        if (isBlank(rawBody) || isBlank(signature)) {
            return false;
        }
        String expected = hmacHex(rawBody, properties.getWebhookSecret());
        return constantTimeEquals(expected, signature.trim());
    }

    public boolean isConfigured() {
        return !isBlank(properties.getKeyId()) && !isBlank(properties.getKeySecret());
    }

    public Map<String, Object> fetchPayment(String gatewayPaymentId) {
        requireKeys();
        if (isBlank(gatewayPaymentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Gateway payment id is required.");
        }
        try {
            Map<String, Object> response = client.get()
                    .uri("/payments/{paymentId}", gatewayPaymentId)
                    .headers(h -> h.setBasicAuth(properties.getKeyId(), properties.getKeySecret()))
                    .retrieve()
                    .body(MAP_TYPE);
            if (response == null || response.get("id") == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                        "Payment gateway did not return payment details.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translate(ex, "fetch payment");
        } catch (ResourceAccessException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_UNAVAILABLE",
                    "Payment gateway is currently unavailable.");
        }
    }

    private void requireKeys() {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED",
                    "Online payment gateway credentials are not configured.");
        }
    }

    private ApiException translate(RestClientResponseException ex, String action) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
            return new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_AUTH_FAILED",
                    "Payment gateway rejected the configured credentials.");
        }
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.UNPROCESSABLE_ENTITY) {
            return new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_REJECTED",
                    "Payment gateway rejected the request to " + action + ".");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                "Unable to " + action + " with the payment gateway.");
    }

    private String hmacHex(String value, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SIGNATURE_CALCULATION_FAILED",
                    "Unable to calculate payment signature.");
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
