package com.revocart.orderfulfillment;

import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.service.InvoiceService;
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

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"eureka.client.enabled=false"}
)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class DebitNotePricingUnavailableIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void pricingProperties(DynamicPropertyRegistry registry) {
        registry.add("revocart.services.pricing-url", () -> "http://127.0.0.1:1");
        registry.add("revocart.internal.token", () -> "debit-note-test-internal-token");
    }

    @Test
    void issueDebitNoteFailsWhenPricingServiceIsUnavailable() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO orders (id, order_number, user_id, status, subtotal, discount_amount,
                    tax_amount, cgst_amount, sgst_amount, igst_amount, shipping_fee, total, currency,
                    ship_full_name, ship_phone, ship_line1, ship_city, ship_state, ship_pincode)
                VALUES (?, ?, ?, 'CONFIRMED', 1000.00, 0.00, 180.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR',
                    'Test Buyer', '9876543210', '1 Test Street', 'Bengaluru', 'Karnataka', '560001')
                """, orderId, "RC-ORD-DNU-" + orderId.toString().substring(0, 8), buyerId);
        jdbcTemplate.update("""
                INSERT INTO gst_invoices (id, invoice_number, order_id, order_number, user_id, invoice_date, status,
                    legal_business_name, business_address, gstin, seller_state, buyer_name, subtotal, discount_amount,
                    taxable_value, cgst_amount, sgst_amount, igst_amount, shipping_fee, final_payable, currency)
                VALUES (?, ?, ?, ?, ?, CURRENT_DATE, 'ISSUED', 'RevoCart Test Pvt Ltd', 'Bengaluru', '29ABCDE1234F1Z5',
                    'Karnataka', 'Test Buyer', 1000.00, 0.00, 1000.00, 90.00, 90.00, 0.00, 0.00, 1180.00, 'INR')
                """, invoiceId, "RC-INV-" + invoiceId.toString().substring(0, 8), orderId,
                "RC-ORD-DNU-" + orderId.toString().substring(0, 8), buyerId);

        assertThatThrownBy(() -> invoiceService.issueDebitNote(actorId, invoiceId,
                new NoteRequest(new BigDecimal("10.00"), null, null, null, "reason")))
                .isInstanceOf(com.revocart.orderfulfillment.exception.ApiException.class)
                .extracting(ex -> ((com.revocart.orderfulfillment.exception.ApiException) ex).getCode())
                .isEqualTo("PRICING_SERVICE_UNAVAILABLE");
    }
}
