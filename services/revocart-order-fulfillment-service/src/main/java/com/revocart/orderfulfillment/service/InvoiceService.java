package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.client.PricingInternalClient;
import com.revocart.orderfulfillment.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class InvoiceService {

    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final JdbcTemplate jdbc;
    private final PricingInternalClient pricingClient;

    public InvoiceService(JdbcTemplate jdbc, PricingInternalClient pricingClient) {
        this.jdbc = jdbc;
        this.pricingClient = pricingClient;
    }

    public InvoiceResponse issueInvoice(UUID actorId, UUID orderId) {
        Long existing = jdbc.queryForObject("SELECT COUNT(*) FROM gst_invoices WHERE order_id = ?",
                Long.class, orderId);
        if (existing != null && existing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_ALREADY_EXISTS",
                    "A GST invoice already exists for this order.");
        }
        Map<String, Object> order = loadOrderMap(orderId);
        String status = String.valueOf(order.get("status"));
        if (Set.of("PENDING_PAYMENT", "CANCELLED").contains(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_ALLOWED",
                    "Invoice cannot be issued for an order in status " + status + ".");
        }
        Map<String, Object> gst = pricingClient.getGstConfiguration();
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT * FROM order_items WHERE order_id = ? ORDER BY name", orderId);
        if (items.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_ITEMS_MISSING", "Order has no invoice items.");
        }
        BigDecimal subtotal = decimal(order.get("subtotal"));
        BigDecimal discount = decimal(order.get("discount_amount"));
        BigDecimal tax = decimal(order.get("tax_amount"));
        BigDecimal cgst = decimal(order.get("cgst_amount"));
        BigDecimal sgst = decimal(order.get("sgst_amount"));
        BigDecimal igst = decimal(order.get("igst_amount"));
        BigDecimal shipping = decimal(order.get("shipping_fee"));
        BigDecimal finalPayable = decimal(order.get("total"));
        UUID invoiceId = UUID.randomUUID();
        String invoiceNumber = nextNumber(String.valueOf(gst.get("invoiceSeriesPrefix")),
                "gst_invoice_number_seq");
        LocalDate invoiceDate = LocalDate.now();
        jdbc.update("""
                INSERT INTO gst_invoices (id, invoice_number, order_id, order_number, user_id, invoice_date, status,
                    legal_business_name, business_address, gstin, seller_state, buyer_name, buyer_phone,
                    delivery_line1, delivery_line2, delivery_city, delivery_state, delivery_pincode,
                    subtotal, discount_amount, taxable_value, cgst_amount, sgst_amount, igst_amount,
                    shipping_fee, final_payable, currency, issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, invoiceId, invoiceNumber, orderId, String.valueOf(order.get("order_number")),
                order.get("user_id"), invoiceDate, String.valueOf(gst.get("legalBusinessName")),
                String.valueOf(gst.get("businessAddress")), String.valueOf(gst.get("gstin")),
                String.valueOf(gst.get("state")), String.valueOf(order.get("ship_full_name")),
                String.valueOf(order.get("ship_phone")), String.valueOf(order.get("ship_line1")),
                order.get("ship_line2"), String.valueOf(order.get("ship_city")),
                String.valueOf(order.get("ship_state")), String.valueOf(order.get("ship_pincode")),
                subtotal, discount, subtotal.subtract(discount), cgst, sgst, igst, shipping,
                finalPayable, order.get("currency"), actorId);
        BigDecimal cgstRatio = tax.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : cgst.divide(tax, 6, RoundingMode.HALF_UP);
        BigDecimal sgstRatio = tax.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : sgst.divide(tax, 6, RoundingMode.HALF_UP);
        BigDecimal igstRatio = tax.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : igst.divide(tax, 6, RoundingMode.HALF_UP);
        for (Map<String, Object> item : items) {
            BigDecimal lineTotal = decimal(item.get("line_total"));
            BigDecimal lineDiscount = subtotal.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : discount.multiply(lineTotal).divide(subtotal, 2, RoundingMode.HALF_UP);
            BigDecimal taxable = lineTotal.subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP);
            Object rateObj = item.get("gst_rate");
            BigDecimal gstRate = rateObj == null ? BigDecimal.ZERO : decimal(rateObj);
            String hsn = item.get("hsn_sac") == null ? null : String.valueOf(item.get("hsn_sac"));
            if (hsn == null || hsn.isBlank()) {
                throw new ApiException(HttpStatus.CONFLICT, "HSN_MISSING",
                        "Order item " + item.get("name") + " has no HSN/SAC captured for invoicing.");
            }
            BigDecimal lineTax = taxable.multiply(gstRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            BigDecimal lineCgst = lineTax.multiply(cgstRatio).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineSgst = lineTax.multiply(sgstRatio).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineIgst = lineTax.multiply(igstRatio).setScale(2, RoundingMode.HALF_UP);
            jdbc.update("""
                    INSERT INTO gst_invoice_items (id, invoice_id, product_id, sku, name, hsn_sac, quantity,
                        unit_price, discount_amount, taxable_value, gst_rate, cgst_amount, sgst_amount,
                        igst_amount, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), invoiceId, item.get("product_id"), item.get("sku"),
                    item.get("name"), hsn, item.get("quantity"), item.get("unit_price"), lineDiscount,
                    taxable, gstRate, lineCgst, lineSgst, lineIgst, taxable.add(lineTax));
        }
        return getInvoice(invoiceId);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getBuyerInvoice(UUID userId, UUID orderId) {
        List<InvoiceResponse> rows = jdbc.query("SELECT * FROM gst_invoices WHERE order_id = ?",
                (rs, n) -> mapInvoice(rs), orderId);
        if (rows.isEmpty() || !rows.get(0).userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(rows.get(0));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID invoiceId) {
        List<InvoiceResponse> rows = jdbc.query("SELECT * FROM gst_invoices WHERE id = ?",
                (rs, n) -> mapInvoice(rs), invoiceId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(rows.get(0));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceByOrder(UUID orderId) {
        List<InvoiceResponse> rows = jdbc.query("SELECT * FROM gst_invoices WHERE order_id = ?",
                (rs, n) -> mapInvoice(rs), orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(rows.get(0));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listInvoices(String status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        String where = status == null || status.isBlank() ? "" : " WHERE status = ?";
        Object[] params = status == null || status.isBlank() ? new Object[0]
                : new Object[]{status.trim().toUpperCase(Locale.ROOT)};
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM gst_invoices" + where, Long.class, params);
        Object[] pageParams = params.length == 1
                ? new Object[]{params[0], safeSize, safePage * safeSize}
                : new Object[]{safeSize, safePage * safeSize};
        List<InvoiceResponse> content = jdbc.query(
                "SELECT * FROM gst_invoices" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapInvoice(rs), pageParams).stream().map(this::withItems).toList();
        long totalElements = total == null ? 0 : total;
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("totalElements", totalElements);
        result.put("totalPages", totalPages);
        result.put("first", safePage == 0);
        result.put("last", totalPages == 0 || safePage >= totalPages - 1);
        return result;
    }

    @Transactional
    public InvoiceResponse cancelInvoice(UUID actorId, UUID invoiceId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Cancellation reason is required.");
        }
        InvoiceResponse invoice = getInvoice(invoiceId);
        if ("CANCELLED".equals(invoice.status())) {
            return invoice;
        }
        Long notes = jdbc.queryForObject(
                "SELECT (SELECT COUNT(*) FROM gst_credit_notes WHERE invoice_id = ?) + " +
                        "(SELECT COUNT(*) FROM gst_debit_notes WHERE invoice_id = ?)",
                Long.class, invoiceId, invoiceId);
        if (notes != null && notes > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_HAS_NOTES",
                    "Invoice cannot be cancelled after credit or debit notes were issued.");
        }
        jdbc.update("""
                UPDATE gst_invoices SET status = 'CANCELLED', cancelled_at = NOW(), cancellation_reason = ?
                WHERE id = ?
                """, reason.trim(), invoiceId);
        return getInvoice(invoiceId);
    }

    @Transactional
    public Map<String, Object> issueCreditNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        InvoiceResponse invoice = getInvoice(invoiceId);
        if (!"ISSUED".equals(invoice.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_ACTIVE",
                    "Credit notes can be issued only against an active invoice.");
        }
        validateNote(request);
        BigDecimal credited = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM gst_credit_notes WHERE invoice_id = ?",
                BigDecimal.class, invoiceId);
        BigDecimal remaining = invoice.finalPayable().subtract(credited == null ? BigDecimal.ZERO : credited);
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(remaining) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CREDIT_NOTE_EXCEEDS_INVOICE",
                    "Credit note amount exceeds the remaining invoice value.");
        }
        UUID id = UUID.randomUUID();
        String number = nextNumber(String.valueOf(jdbc.queryForObject(
                "SELECT invoice_series_prefix FROM gst_registration WHERE active = TRUE LIMIT 1", String.class))
                + "-CN", "gst_credit_note_number_seq");
        jdbc.update("""
                INSERT INTO gst_credit_notes (id, credit_note_number, invoice_id, order_id, amount,
                    cgst_amount, sgst_amount, igst_amount, reason, issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, number, invoiceId, invoice.orderId(), amount,
                request.cgstAmount() == null ? BigDecimal.ZERO : request.cgstAmount(),
                request.sgstAmount() == null ? BigDecimal.ZERO : request.sgstAmount(),
                request.igstAmount() == null ? BigDecimal.ZERO : request.igstAmount(),
                request.reason().trim(), actorId);
        return Map.of("id", id, "creditNoteNumber", number, "invoiceId", invoiceId,
                "amount", amount, "status", "ISSUED");
    }

    @Transactional
    public Map<String, Object> issueDebitNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        InvoiceResponse invoice = getInvoice(invoiceId);
        if (!"ISSUED".equals(invoice.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_ACTIVE",
                    "Debit notes can be issued only against an active invoice.");
        }
        validateNote(request);
        UUID id = UUID.randomUUID();
        String number = nextNumber(String.valueOf(jdbc.queryForObject(
                "SELECT invoice_series_prefix FROM gst_registration WHERE active = TRUE LIMIT 1", String.class))
                + "-DN", "gst_debit_note_number_seq");
        jdbc.update("""
                INSERT INTO gst_debit_notes (id, debit_note_number, invoice_id, order_id, amount, reason,
                    issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, number, invoiceId, invoice.orderId(), request.amount().setScale(2, RoundingMode.HALF_UP),
                request.reason().trim(), actorId);
        return Map.of("id", id, "debitNoteNumber", number, "invoiceId", invoiceId,
                "amount", request.amount(), "status", "ISSUED");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> gstReport(String from, String to) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            where.append(" AND invoice_date >= ?");
            params.add(java.sql.Date.valueOf(fromDate));
        }
        if (toDate != null) {
            where.append(" AND invoice_date <= ?");
            params.add(java.sql.Date.valueOf(toDate));
        }
        Map<String, Object> summary = jdbc.queryForObject("""
                SELECT COUNT(*) AS invoice_count,
                       COALESCE(SUM(taxable_value), 0) AS taxable_value,
                       COALESCE(SUM(cgst_amount), 0) AS cgst_collected,
                       COALESCE(SUM(sgst_amount), 0) AS sgst_collected,
                       COALESCE(SUM(igst_amount), 0) AS igst_collected,
                       COALESCE(SUM(final_payable), 0) AS invoiced_total
                FROM gst_invoices WHERE status = 'ISSUED'""" + where,
                (rs, n) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("invoiceCount", rs.getLong("invoice_count"));
                    row.put("taxableValue", rs.getBigDecimal("taxable_value"));
                    row.put("cgstCollected", rs.getBigDecimal("cgst_collected"));
                    row.put("sgstCollected", rs.getBigDecimal("sgst_collected"));
                    row.put("igstCollected", rs.getBigDecimal("igst_collected"));
                    row.put("invoicedTotal", rs.getBigDecimal("invoiced_total"));
                    return row;
                }, params.toArray());
        Map<String, Object> notes = jdbc.queryForObject("""
                SELECT COALESCE(SUM(c.amount), 0) AS credit_note_total,
                       COALESCE(SUM(c.cgst_amount), 0) AS credit_cgst,
                       COALESCE(SUM(c.sgst_amount), 0) AS credit_sgst,
                       COALESCE(SUM(c.igst_amount), 0) AS credit_igst
                FROM gst_credit_notes c JOIN gst_invoices i ON i.id = c.invoice_id
                WHERE 1 = 1""" + where.replace("invoice_date", "i.invoice_date").replace("status", "i.status")
                        + " AND i.status = 'ISSUED'",
                (rs, n) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("creditNoteTotal", rs.getBigDecimal("credit_note_total"));
                    row.put("creditCgst", rs.getBigDecimal("credit_cgst"));
                    row.put("creditSgst", rs.getBigDecimal("credit_sgst"));
                    row.put("creditIgst", rs.getBigDecimal("credit_igst"));
                    return row;
                }, params.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(summary == null ? Map.of() : summary);
        result.put("creditNotes", notes);
        result.put("netCgst", decimal(summary == null ? null : summary.get("cgstCollected"))
                .subtract(decimal(notes == null ? null : notes.get("creditCgst"))));
        result.put("netSgst", decimal(summary == null ? null : summary.get("sgstCollected"))
                .subtract(decimal(notes == null ? null : notes.get("creditSgst"))));
        result.put("netIgst", decimal(summary == null ? null : summary.get("igstCollected"))
                .subtract(decimal(notes == null ? null : notes.get("creditIgst"))));
        return result;
    }

    private InvoiceResponse withItems(InvoiceResponse invoice) {
        List<Map<String, Object>> items = jdbc.query("""
                SELECT * FROM gst_invoice_items WHERE invoice_id = ? ORDER BY name
                """, (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getObject("id", UUID.class));
            m.put("productId", rs.getObject("product_id", UUID.class));
            m.put("sku", rs.getString("sku"));
            m.put("name", rs.getString("name"));
            m.put("hsnSac", rs.getString("hsn_sac"));
            m.put("quantity", rs.getInt("quantity"));
            m.put("unitPrice", rs.getBigDecimal("unit_price"));
            m.put("discountAmount", rs.getBigDecimal("discount_amount"));
            m.put("taxableValue", rs.getBigDecimal("taxable_value"));
            m.put("gstRate", rs.getBigDecimal("gst_rate"));
            m.put("cgstAmount", rs.getBigDecimal("cgst_amount"));
            m.put("sgstAmount", rs.getBigDecimal("sgst_amount"));
            m.put("igstAmount", rs.getBigDecimal("igst_amount"));
            m.put("lineTotal", rs.getBigDecimal("line_total"));
            return m;
        }, invoice.id());
        return new InvoiceResponse(invoice.id(), invoice.invoiceNumber(), invoice.orderId(),
                invoice.orderNumber(), invoice.userId(), invoice.invoiceDate(), invoice.status(),
                invoice.legalBusinessName(), invoice.businessAddress(), invoice.gstin(), invoice.sellerState(),
                invoice.buyerName(), invoice.buyerPhone(), invoice.deliveryLine1(), invoice.deliveryLine2(),
                invoice.deliveryCity(), invoice.deliveryState(), invoice.deliveryPincode(), invoice.subtotal(),
                invoice.discountAmount(), invoice.taxableValue(), invoice.cgstAmount(), invoice.sgstAmount(),
                invoice.igstAmount(), invoice.shippingFee(), invoice.finalPayable(), invoice.currency(),
                invoice.issuedBy(), invoice.createdAt(), invoice.cancelledAt(), invoice.cancellationReason(), items);
    }

    private InvoiceResponse mapInvoice(ResultSet rs) throws SQLException {
        return new InvoiceResponse(rs.getObject("id", UUID.class), rs.getString("invoice_number"),
                rs.getObject("order_id", UUID.class), rs.getString("order_number"),
                rs.getObject("user_id", UUID.class), rs.getObject("invoice_date", LocalDate.class),
                rs.getString("status"), rs.getString("legal_business_name"), rs.getString("business_address"),
                rs.getString("gstin"), rs.getString("seller_state"), rs.getString("buyer_name"),
                rs.getString("buyer_phone"), rs.getString("delivery_line1"), rs.getString("delivery_line2"),
                rs.getString("delivery_city"), rs.getString("delivery_state"), rs.getString("delivery_pincode"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount_amount"),
                rs.getBigDecimal("taxable_value"), rs.getBigDecimal("cgst_amount"), rs.getBigDecimal("sgst_amount"),
                rs.getBigDecimal("igst_amount"), rs.getBigDecimal("shipping_fee"), rs.getBigDecimal("final_payable"),
                rs.getString("currency"), rs.getObject("issued_by", UUID.class),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("cancelled_at")),
                rs.getString("cancellation_reason"), List.of());
    }

    private Map<String, Object> loadOrderMap(UUID orderId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM orders WHERE id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return rows.get(0);
    }

    private String nextNumber(String prefix, String sequence) {
        Long value = jdbc.queryForObject("SELECT nextval('" + sequence + "')", Long.class);
        return prefix + "-" + LocalDate.now().format(DATE_COMPACT) + "-" + String.format("%06d", value);
    }

    private void validateNote(NoteRequest request) {
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.reason() == null || request.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Note amount and reason are required.");
        }
        BigDecimal cgst = request.cgstAmount() == null ? BigDecimal.ZERO : request.cgstAmount();
        BigDecimal sgst = request.sgstAmount() == null ? BigDecimal.ZERO : request.sgstAmount();
        BigDecimal igst = request.igstAmount() == null ? BigDecimal.ZERO : request.igstAmount();
        if (cgst.compareTo(BigDecimal.ZERO) < 0 || sgst.compareTo(BigDecimal.ZERO) < 0
                || igst.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Tax amounts cannot be negative.");
        }
        if (cgst.add(sgst).add(igst).compareTo(request.amount()) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Note tax components cannot exceed the note amount.");
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must use ISO yyyy-MM-dd format.");
        }
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record NoteRequest(BigDecimal amount, BigDecimal cgstAmount, BigDecimal sgstAmount,
                              BigDecimal igstAmount, String reason) {
    }

    public record InvoiceResponse(UUID id, String invoiceNumber, UUID orderId, String orderNumber, UUID userId,
                                  LocalDate invoiceDate, String status, String legalBusinessName,
                                  String businessAddress, String gstin, String sellerState, String buyerName,
                                  String buyerPhone, String deliveryLine1, String deliveryLine2,
                                  String deliveryCity, String deliveryState, String deliveryPincode,
                                  BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxableValue,
                                  BigDecimal cgstAmount, BigDecimal sgstAmount, BigDecimal igstAmount,
                                  BigDecimal shippingFee, BigDecimal finalPayable, String currency,
                                  UUID issuedBy, Instant createdAt, Instant cancelledAt,
                                  String cancellationReason, List<Map<String, Object>> items) {
    }
}
