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
class CreditNoteIssuanceIT {

    private static final String INTERNAL_TOKEN = "credit-note-test-internal-token";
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
    void issueCreditNoteSucceedsForIssuedInvoice() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-CN-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-CN-SKU', 'Credit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        var result = invoiceService.issueCreditNote(actorId, invoice.id(),
                new NoteRequest(new java.math.BigDecimal("100.00"), new java.math.BigDecimal("9.00"),
                        new java.math.BigDecimal("9.00"), java.math.BigDecimal.ZERO, "Test credit note"));

        assertThat(result).containsKey("creditNoteNumber");
        assertThat(result.get("status")).isEqualTo("ISSUED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM gst_credit_notes WHERE invoice_id = ?", Integer.class, invoice.id()))
                .isEqualTo(1);
    }

    @Test
    void issueCreditNoteDerivesTaxForPartialAdjustment() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-CNPART-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-CNPART-SKU', 'Credit Tax Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        var result = invoiceService.issueCreditNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("100.00"), new java.math.BigDecimal("999.00"),
                        new java.math.BigDecimal("999.00"), new java.math.BigDecimal("999.00"), "partial"));
        assertThat(result).containsKey("creditNoteNumber");
        java.math.BigDecimal cgst = jdbcTemplate.queryForObject(
                "SELECT cgst_amount FROM gst_credit_notes WHERE invoice_id = ?", java.math.BigDecimal.class, invoice.id());
        java.math.BigDecimal sgst = jdbcTemplate.queryForObject(
                "SELECT sgst_amount FROM gst_credit_notes WHERE invoice_id = ?", java.math.BigDecimal.class, invoice.id());
        assertThat(cgst).isEqualByComparingTo("7.63");
        assertThat(sgst).isEqualByComparingTo("7.63");
    }

    @Test
    void issueCreditNoteSupportsFullAdjustment() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-CNFULL-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-CNFULL-SKU', 'Credit Tax Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        var result = invoiceService.issueCreditNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("1180.00"), null, null, null, "full"));
        assertThat(result).containsKey("creditNoteNumber");
        java.math.BigDecimal cgst = jdbcTemplate.queryForObject(
                "SELECT cgst_amount FROM gst_credit_notes WHERE invoice_id = ?", java.math.BigDecimal.class, invoice.id());
        java.math.BigDecimal sgst = jdbcTemplate.queryForObject(
                "SELECT sgst_amount FROM gst_credit_notes WHERE invoice_id = ?", java.math.BigDecimal.class, invoice.id());
        assertThat(cgst).isEqualByComparingTo("90.00");
        assertThat(sgst).isEqualByComparingTo("90.00");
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
    void issueCreditNoteRejectsAmountExceedingRemainingValue() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-CNR1-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-CNR1-SKU', 'Credit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        invoiceService.issueCreditNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("1000.00"), null, null, null, "first"));

        assertThatThrownBy(() -> invoiceService.issueCreditNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("200.00"), null, null, null, "second")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("CREDIT_NOTE_EXCEEDS_INVOICE");
    }

    @Test
    void issueCreditNoteRejectsInactiveInvoice() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-CNC-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-CNC-SKU', 'Credit Note Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        var invoice = invoiceService.issueInvoice(actorId, orderId);
        invoiceService.cancelInvoice(actorId, invoice.id(), "cancelled");

        assertThatThrownBy(() -> invoiceService.issueCreditNote(actorId, invoice.id(),
                new com.revocart.orderfulfillment.dto.request.NoteRequest(
                        new java.math.BigDecimal("10.00"), null, null, null, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("INVOICE_NOT_ACTIVE");
    }
}
