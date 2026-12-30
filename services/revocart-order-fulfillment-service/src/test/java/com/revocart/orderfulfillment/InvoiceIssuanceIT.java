package com.revocart.orderfulfillment;

import com.revocart.orderfulfillment.dto.response.InvoiceResponse;
import com.revocart.orderfulfillment.service.InvoiceService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression test for invoice issuance: the order service must call the pricing
 * service at /internal/v1/pricing/gst-configuration and issueInvoice must run in
 * its own transaction so the native inserts succeed without an outer transaction.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"eureka.client.enabled=false"}
)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class InvoiceIssuanceIT {

    private static final String INTERNAL_TOKEN = "invoice-test-internal-token";
    private static final String EXPECTED_GST_PATH = "/internal/v1/pricing/gst-configuration";
    private static final List<String> REQUESTED_PATHS = new CopyOnWriteArrayList<>();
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

    @BeforeEach
    void clearRequests() {
        REQUESTED_PATHS.clear();
    }

    @Test
    void issueInvoiceCallsInternalPricingPathAndPersistsWithoutOuterTransaction() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-INV-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO order_items (id, order_id, product_id, sku, name, product_type,
                    unit_price, quantity, line_total, hsn_sac, gst_rate)
                VALUES (?, ?, ?, 'RC-INV-SKU', 'Invoice Test Product', 'NEW', 1000.00, 1, 1000.00, '8517', 18.00)
                """, UUID.randomUUID(), orderId, UUID.randomUUID());

        // No test-level transaction: issueInvoice must open its own transaction.
        InvoiceResponse invoice = invoiceService.issueInvoice(actorId, orderId);

        assertThat(REQUESTED_PATHS)
                .containsExactly("GET " + EXPECTED_GST_PATH);
        assertThat(invoice.status()).isEqualTo("ISSUED");
        assertThat(invoice.orderId()).isEqualTo(orderId);
        assertThat(invoice.gstin()).isEqualTo("29ABCDE1234F1Z5");
        assertThat(invoice.finalPayable()).isEqualByComparingTo("1180.00");
        assertThat(invoice.items()).hasSize(1);
        assertThat(invoice.invoiceNumber()).startsWith("RC-INV-");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM gst_invoices WHERE order_id = ?", Integer.class, orderId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM gst_invoice_items WHERE invoice_id = ?", Integer.class, invoice.id()))
                .isEqualTo(1);
    }

    private static HttpServer startPricingStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                REQUESTED_PATHS.add(exchange.getRequestMethod() + " " + path);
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
}
