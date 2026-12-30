package com.revocart.orderfulfillment;

import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.service.InvoiceService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"eureka.client.enabled=false"}
)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class DebitNoteIssuanceIT {

    private static final String INTERNAL_TOKEN = "debit-note-test-internal-token";
    private static final String EXPECTED_GST_PATH = "/internal/v1/pricing/gst-configuration";
    private static final HttpServer PRICING_STUB = startPricingStub();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void pricingProperties(DynamicPropertyRegistry registry) {
        registry.add("revocart.services.pricing-url",
                () -> "http://127.0.0.1:" + PRICING_STUB.getAddress().getPort());
        registry.add("revocart.internal.token", () -> INTERNAL_TOKEN);
    }

    @Test
    void issueDebitNoteSucceedsForIssuedInvoice() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-DN-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-DN-SKU', 'Debit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        var result = invoiceService.issueDebitNote(actorId, invoice.id(),
                new NoteRequest(new java.math.BigDecimal("50.00"), new java.math.BigDecimal("4.50"),
                        new java.math.BigDecimal("4.50"), java.math.BigDecimal.ZERO, "Test debit note"));

        assertThat(result).containsKey("debitNoteNumber");
        assertThat(result.get("status")).isEqualTo("ISSUED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM gst_debit_notes WHERE invoice_id = ?", Integer.class, invoice.id()))
                .isEqualTo(1);
    }

    @Test
    void issueDebitNoteRejectsUnknownInvoice() {
        assertThatThrownBy(() -> invoiceService.issueDebitNote(UUID.randomUUID(), UUID.randomUUID(),
                new NoteRequest(new java.math.BigDecimal("10.00"), null, null, null, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("INVOICE_NOT_FOUND");
    }

    @Test
    void issueDebitNoteRejectsInvalidAmount() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-DN2-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-DN-SKU2', 'Debit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);

        assertThatThrownBy(() -> invoiceService.issueDebitNote(actorId, invoice.id(),
                new NoteRequest(java.math.BigDecimal.ZERO, null, null, null, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("VALIDATION_FAILED");

        assertThatThrownBy(() -> invoiceService.issueDebitNote(actorId, invoice.id(),
                new NoteRequest(new java.math.BigDecimal("10.00"), new java.math.BigDecimal("9.00"),
                        new java.math.BigDecimal("9.00"), java.math.BigDecimal.ZERO, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void issueDebitNoteRejectsAmountExceedingInvoice() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-DN3-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-DN-SKU3', 'Debit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        assertThatThrownBy(() -> invoiceService.issueDebitNote(actorId, invoice.id(),
                new NoteRequest(new java.math.BigDecimal("2000.00"), null, null, null, "too large")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("DEBIT_NOTE_EXCEEDS_INVOICE");
    }

    private static HttpServer startPricingStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String token = exchange.getRequestHeaders().getFirst("X-Internal-Token");
                int status;
                String body;
                if ("GET".equals(exchange.getRequestMethod())
                        && EXPECTED_GST_PATH.equals(path)
                        && INTERNAL_TOKEN.equals(token)) {
                    status = 200;
                    body = """
                            {
                              "legalBusinessName": "RevoCart Test Pvt Ltd",
                              "businessAddress": "Bengaluru, Karnataka",
                              "gstin": "29ABCDE1234F1Z5",
                              "state": "Karnataka",
                              "stateCode": "29",
                              "invoiceSeriesPrefix": "RC-INV",
                              "active": true
                            }
                            """;
                } else {
                    status = 404;
                    body = "{\"status\":404,\"code\":\"NOT_FOUND\"}";
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @Test
    void issueDebitNoteRejectsInactiveInvoice() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-DNI-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-DNI-SKU', 'Debit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        invoiceService.cancelInvoice(actorId, invoice.id(), "cancelled");

        assertThatThrownBy(() -> invoiceService.issueDebitNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("10.00"), null, null, null, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("INVOICE_NOT_ACTIVE");
    }
}
