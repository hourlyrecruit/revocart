package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.dto.response.InvoiceResponse;

import com.revocart.orderfulfillment.client.PricingInternalClient;
import com.revocart.orderfulfillment.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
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

@Repository
public class InvoiceRepository {

    private static final DateTimeFormatter DATE_COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EntityManager em;
    private final PricingInternalClient pricingClient;

    public InvoiceRepository(EntityManager em, PricingInternalClient pricingClient) {
        this.em = em;
        this.pricingClient = pricingClient;
    }

    @Transactional
    public InvoiceResponse issueInvoice(UUID actorId, UUID orderId) {
        Long existing = singleLong("SELECT COUNT(*) FROM gst_invoices WHERE order_id = ?", orderId);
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
        List<Tuple> itemTuples = queryTuples("SELECT * FROM order_items WHERE order_id = ? ORDER BY name", orderId);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Tuple t : itemTuples) items.add(tupleToMap(t));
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
        em.createNativeQuery("""
                INSERT INTO gst_invoices (id, invoice_number, order_id, order_number, user_id, invoice_date, status,
                    legal_business_name, business_address, gstin, seller_state, buyer_name, buyer_phone,
                    delivery_line1, delivery_line2, delivery_city, delivery_state, delivery_pincode,
                    subtotal, discount_amount, taxable_value, cgst_amount, sgst_amount, igst_amount,
                    shipping_fee, final_payable, currency, issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, invoiceId).setParameter(2, invoiceNumber).setParameter(3, orderId)
                .setParameter(4, String.valueOf(order.get("order_number"))).setParameter(5, order.get("user_id"))
                .setParameter(6, invoiceDate).setParameter(7, String.valueOf(gst.get("legalBusinessName")))
                .setParameter(8, String.valueOf(gst.get("businessAddress"))).setParameter(9, String.valueOf(gst.get("gstin")))
                .setParameter(10, String.valueOf(gst.get("state"))).setParameter(11, String.valueOf(order.get("ship_full_name")))
                .setParameter(12, String.valueOf(order.get("ship_phone"))).setParameter(13, String.valueOf(order.get("ship_line1")))
                .setParameter(14, order.get("ship_line2")).setParameter(15, String.valueOf(order.get("ship_city")))
                .setParameter(16, String.valueOf(order.get("ship_state"))).setParameter(17, String.valueOf(order.get("ship_pincode")))
                .setParameter(18, subtotal).setParameter(19, discount).setParameter(20, subtotal.subtract(discount))
                .setParameter(21, cgst).setParameter(22, sgst).setParameter(23, igst).setParameter(24, shipping)
                .setParameter(25, finalPayable).setParameter(26, order.get("currency")).setParameter(27, actorId)
                .executeUpdate();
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
            em.createNativeQuery("""
                    INSERT INTO gst_invoice_items (id, invoice_id, product_id, sku, name, hsn_sac, quantity,
                        unit_price, discount_amount, taxable_value, gst_rate, cgst_amount, sgst_amount,
                        igst_amount, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, invoiceId)
                    .setParameter(3, item.get("product_id")).setParameter(4, item.get("sku"))
                    .setParameter(5, item.get("name")).setParameter(6, hsn).setParameter(7, item.get("quantity"))
                    .setParameter(8, item.get("unit_price")).setParameter(9, lineDiscount)
                    .setParameter(10, taxable).setParameter(11, gstRate).setParameter(12, lineCgst)
                    .setParameter(13, lineSgst).setParameter(14, lineIgst)
                    .setParameter(15, taxable.add(lineTax)).executeUpdate();
        }
        return getInvoice(invoiceId);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getBuyerInvoice(UUID userId, UUID orderId) {
        List<Tuple> rows = queryTuples("SELECT * FROM gst_invoices WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        InvoiceResponse inv = mapInvoice(rows.get(0));
        if (!inv.userId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(inv);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID invoiceId) {
        List<Tuple> rows = queryTuples("SELECT * FROM gst_invoices WHERE id = ?", invoiceId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(mapInvoice(rows.get(0)));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceByOrder(UUID orderId) {
        List<Tuple> rows = queryTuples("SELECT * FROM gst_invoices WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Invoice was not found.");
        }
        return withItems(mapInvoice(rows.get(0)));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listInvoices(String status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        String where = status == null || status.isBlank() ? "" : " WHERE status = ?";
        Object[] params = status == null || status.isBlank() ? new Object[0]
                : new Object[]{status.trim().toUpperCase(Locale.ROOT)};
        Long total = params.length == 0 ? singleLong("SELECT COUNT(*) FROM gst_invoices")
                : singleLong("SELECT COUNT(*) FROM gst_invoices" + where, params[0]);
        Object[] pageParams = params.length == 0
                ? new Object[]{safeSize, safePage * safeSize}
                : new Object[]{params[0], safeSize, safePage * safeSize};
        String sql = params.length == 0
                ? "SELECT * FROM gst_invoices ORDER BY created_at DESC LIMIT ? OFFSET ?"
                : "SELECT * FROM gst_invoices" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?";
        List<Tuple> rows = queryTuplesWithParams(sql, pageParams);
        List<InvoiceResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            content.add(withItems(mapInvoice(t)));
        }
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
        Long notes = singleLong("""
                SELECT (SELECT COUNT(*) FROM gst_credit_notes WHERE invoice_id = ?) +
                        (SELECT COUNT(*) FROM gst_debit_notes WHERE invoice_id = ?)
                """, invoiceId, invoiceId);
        if (notes != null && notes > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_HAS_NOTES",
                    "Invoice cannot be cancelled after credit or debit notes were issued.");
        }
        em.createNativeQuery("""
                UPDATE gst_invoices SET status = 'CANCELLED', cancelled_at = NOW(), cancellation_reason = ?
                WHERE id = ?
                """)
                .setParameter(1, reason.trim()).setParameter(2, invoiceId).executeUpdate();
        return getInvoice(invoiceId);
    }

    @Transactional
    // Credit note tax rule: CGST, SGST and IGST are derived from the original invoice
    // using amount / invoice finalPayable. The request tax values are ignored.
    // The note amount cannot exceed the remaining invoice value.
    public Map<String, Object> issueCreditNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        InvoiceResponse invoice = getInvoice(invoiceId);
        if (!"ISSUED".equals(invoice.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_ACTIVE",
                    "Credit notes can be issued only against an active invoice.");
        }
        validateNote(request, false);
        BigDecimal credited = singleBigDecimal("SELECT COALESCE(SUM(amount), 0) FROM gst_credit_notes WHERE invoice_id = ?", invoiceId);
        BigDecimal remaining = invoice.finalPayable().subtract(credited == null ? BigDecimal.ZERO : credited);
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(remaining) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CREDIT_NOTE_EXCEEDS_INVOICE",
                    "Credit note amount exceeds the remaining invoice value.");
        }
        // Derive GST from the original invoice so credit notes cannot carry arbitrary tax values.
        BigDecimal invoiceTotal = invoice.finalPayable();
        BigDecimal cgstAmount = BigDecimal.ZERO;
        BigDecimal sgstAmount = BigDecimal.ZERO;
        BigDecimal igstAmount = BigDecimal.ZERO;
        if (invoiceTotal.compareTo(BigDecimal.ZERO) > 0) {
            cgstAmount = invoice.cgstAmount().multiply(amount).divide(invoiceTotal, 2, RoundingMode.HALF_UP);
            sgstAmount = invoice.sgstAmount().multiply(amount).divide(invoiceTotal, 2, RoundingMode.HALF_UP);
            igstAmount = invoice.igstAmount().multiply(amount).divide(invoiceTotal, 2, RoundingMode.HALF_UP);
        }
        UUID id = UUID.randomUUID();
        Map<String, Object> gst = pricingClient.getGstConfiguration();
        String prefix = gst.get("invoiceSeriesPrefix") == null ? "RC-INV" : String.valueOf(gst.get("invoiceSeriesPrefix"));
        String number = nextNumber(prefix + "-CN", "gst_credit_note_number_seq");
        em.createNativeQuery("""
                INSERT INTO gst_credit_notes (id, credit_note_number, invoice_id, order_id, amount,
                    cgst_amount, sgst_amount, igst_amount, reason, issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, number).setParameter(3, invoiceId)
                .setParameter(4, invoice.orderId()).setParameter(5, amount)
                .setParameter(6, cgstAmount)
                .setParameter(7, sgstAmount)
                .setParameter(8, igstAmount)
                .setParameter(9, request.reason().trim()).setParameter(10, actorId).executeUpdate();
        return Map.of("id", id, "creditNoteNumber", number, "invoiceId", invoiceId,
                "amount", amount, "status", "ISSUED");
    }

    // Debit note tax rule: tax values are validated but not stored.
    // Each debit note amount is capped to the original invoice finalPayable.
    // A cumulative cap across multiple debit notes is not implemented.
    @Transactional
    public Map<String, Object> issueDebitNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        InvoiceResponse invoice = getInvoice(invoiceId);
        if (!"ISSUED".equals(invoice.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_NOT_ACTIVE",
                    "Debit notes can be issued only against an active invoice.");
        }
        validateNote(request, true);
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(invoice.finalPayable()) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "DEBIT_NOTE_EXCEEDS_INVOICE",
                    "Debit note amount exceeds the original invoice value.");
        }
        UUID id = UUID.randomUUID();
        Map<String, Object> gst = pricingClient.getGstConfiguration();
        String prefix = gst.get("invoiceSeriesPrefix") == null ? "RC-INV" : String.valueOf(gst.get("invoiceSeriesPrefix"));
        String number = nextNumber(prefix + "-DN", "gst_debit_note_number_seq");
        em.createNativeQuery("""
                INSERT INTO gst_debit_notes (id, debit_note_number, invoice_id, order_id, amount, reason,
                    issued_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, number).setParameter(3, invoiceId)
                .setParameter(4, invoice.orderId()).setParameter(5, amount)
                .setParameter(6, request.reason().trim()).setParameter(7, actorId).executeUpdate();
        return Map.of("id", id, "debitNoteNumber", number, "invoiceId", invoiceId,
                "amount", request.amount(), "status", "ISSUED");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> gstReport(String from, String to) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            where.append(" AND invoice_date >= ?");
            params.add(Date.valueOf(fromDate));
        }
        if (toDate != null) {
            where.append(" AND invoice_date <= ?");
            params.add(Date.valueOf(toDate));
        }
        Tuple summaryTuple = params.isEmpty()
                ? queryTuples("SELECT COUNT(*) AS invoice_count, COALESCE(SUM(taxable_value), 0) AS taxable_value, " +
                        "COALESCE(SUM(cgst_amount), 0) AS cgst_collected, COALESCE(SUM(sgst_amount), 0) AS sgst_collected, " +
                        "COALESCE(SUM(igst_amount), 0) AS igst_collected, COALESCE(SUM(final_payable), 0) AS invoiced_total " +
                        "FROM gst_invoices WHERE status = 'ISSUED'").get(0)
                : queryTuples("SELECT COUNT(*) AS invoice_count, COALESCE(SUM(taxable_value), 0) AS taxable_value, " +
                        "COALESCE(SUM(cgst_amount), 0) AS cgst_collected, COALESCE(SUM(sgst_amount), 0) AS sgst_collected, " +
                        "COALESCE(SUM(igst_amount), 0) AS igst_collected, COALESCE(SUM(final_payable), 0) AS invoiced_total " +
                        "FROM gst_invoices WHERE status = 'ISSUED'" + where, params.toArray()).get(0);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("invoiceCount", ((Number) summaryTuple.get("invoice_count")).longValue());
        summary.put("taxableValue", summaryTuple.get("taxable_value"));
        summary.put("cgstCollected", summaryTuple.get("cgst_collected"));
        summary.put("sgstCollected", summaryTuple.get("sgst_collected"));
        summary.put("igstCollected", summaryTuple.get("igst_collected"));
        summary.put("invoicedTotal", summaryTuple.get("invoiced_total"));

        String notesWhere = where.toString().replace("invoice_date", "i.invoice_date");
        Tuple notesTuple = params.isEmpty()
                ? queryTuples("SELECT COALESCE(SUM(c.amount), 0) AS credit_note_total, " +
                        "COALESCE(SUM(c.cgst_amount), 0) AS credit_cgst, COALESCE(SUM(c.sgst_amount), 0) AS credit_sgst, " +
                        "COALESCE(SUM(c.igst_amount), 0) AS credit_igst " +
                        "FROM gst_credit_notes c JOIN gst_invoices i ON i.id = c.invoice_id " +
                        "WHERE 1 = 1 AND i.status = 'ISSUED'").get(0)
                : queryTuples("SELECT COALESCE(SUM(c.amount), 0) AS credit_note_total, " +
                        "COALESCE(SUM(c.cgst_amount), 0) AS credit_cgst, COALESCE(SUM(c.sgst_amount), 0) AS credit_sgst, " +
                        "COALESCE(SUM(c.igst_amount), 0) AS credit_igst " +
                        "FROM gst_credit_notes c JOIN gst_invoices i ON i.id = c.invoice_id " +
                        "WHERE 1 = 1" + notesWhere + " AND i.status = 'ISSUED'", params.toArray()).get(0);
        Map<String, Object> notes = new LinkedHashMap<>();
        notes.put("creditNoteTotal", notesTuple.get("credit_note_total"));
        notes.put("creditCgst", notesTuple.get("credit_cgst"));
        notes.put("creditSgst", notesTuple.get("credit_sgst"));
        notes.put("creditIgst", notesTuple.get("credit_igst"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(summary);
        result.put("creditNotes", notes);
        result.put("netCgst", decimal(summary.get("cgstCollected")).subtract(decimal(notes.get("creditCgst"))));
        result.put("netSgst", decimal(summary.get("sgstCollected")).subtract(decimal(notes.get("creditSgst"))));
        result.put("netIgst", decimal(summary.get("igstCollected")).subtract(decimal(notes.get("creditIgst"))));
        return result;
    }

    private InvoiceResponse withItems(InvoiceResponse invoice) {
        List<Tuple> itemRows = queryTuples("SELECT * FROM gst_invoice_items WHERE invoice_id = ? ORDER BY name", invoice.id());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Tuple t : itemRows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.get("id", UUID.class));
            m.put("productId", t.get("product_id", UUID.class));
            m.put("sku", t.get("sku", String.class));
            m.put("name", t.get("name", String.class));
            m.put("hsnSac", t.get("hsn_sac", String.class));
            m.put("quantity", ((Number) t.get("quantity")).intValue());
            m.put("unitPrice", t.get("unit_price", BigDecimal.class));
            m.put("discountAmount", t.get("discount_amount", BigDecimal.class));
            m.put("taxableValue", t.get("taxable_value", BigDecimal.class));
            m.put("gstRate", t.get("gst_rate", BigDecimal.class));
            m.put("cgstAmount", t.get("cgst_amount", BigDecimal.class));
            m.put("sgstAmount", t.get("sgst_amount", BigDecimal.class));
            m.put("igstAmount", t.get("igst_amount", BigDecimal.class));
            m.put("lineTotal", t.get("line_total", BigDecimal.class));
            items.add(m);
        }
        return new InvoiceResponse(invoice.id(), invoice.invoiceNumber(), invoice.orderId(),
                invoice.orderNumber(), invoice.userId(), invoice.invoiceDate(), invoice.status(),
                invoice.legalBusinessName(), invoice.businessAddress(), invoice.gstin(), invoice.sellerState(),
                invoice.buyerName(), invoice.buyerPhone(), invoice.deliveryLine1(), invoice.deliveryLine2(),
                invoice.deliveryCity(), invoice.deliveryState(), invoice.deliveryPincode(), invoice.subtotal(),
                invoice.discountAmount(), invoice.taxableValue(), invoice.cgstAmount(), invoice.sgstAmount(),
                invoice.igstAmount(), invoice.shippingFee(), invoice.finalPayable(), invoice.currency(),
                invoice.issuedBy(), invoice.createdAt(), invoice.cancelledAt(), invoice.cancellationReason(), items);
    }

    private InvoiceResponse mapInvoice(Tuple t) {
        Object invoiceDateObj = t.get("invoice_date");
        LocalDate invoiceDate = invoiceDateObj instanceof LocalDate ld ? ld
                : invoiceDateObj instanceof java.sql.Date sd ? sd.toLocalDate() : null;
        return new InvoiceResponse(t.get("id", UUID.class), t.get("invoice_number", String.class),
                t.get("order_id", UUID.class), t.get("order_number", String.class),
                t.get("user_id", UUID.class), invoiceDate,
                t.get("status", String.class), t.get("legal_business_name", String.class),
                t.get("business_address", String.class), t.get("gstin", String.class),
                t.get("seller_state", String.class), t.get("buyer_name", String.class),
                t.get("buyer_phone", String.class), t.get("delivery_line1", String.class),
                t.get("delivery_line2", String.class), t.get("delivery_city", String.class),
                t.get("delivery_state", String.class), t.get("delivery_pincode", String.class),
                t.get("subtotal", BigDecimal.class), t.get("discount_amount", BigDecimal.class),
                t.get("taxable_value", BigDecimal.class), t.get("cgst_amount", BigDecimal.class),
                t.get("sgst_amount", BigDecimal.class), t.get("igst_amount", BigDecimal.class),
                t.get("shipping_fee", BigDecimal.class), t.get("final_payable", BigDecimal.class),
                t.get("currency", String.class), t.get("issued_by", UUID.class),
                toInstant(t.get("created_at")), toInstant(t.get("cancelled_at")),
                t.get("cancellation_reason", String.class), List.of());
    }

    private Map<String, Object> loadOrderMap(UUID orderId) {
        List<Tuple> rows = queryTuples("SELECT * FROM orders WHERE id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found.");
        }
        return tupleToMap(rows.get(0));
    }

    private Map<String, Object> tupleToMap(Tuple t) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (TupleElement<?> e : t.getElements()) {
            m.put(e.getAlias(), t.get(e));
        }
        return m;
    }

    // Sequence numbers may have gaps. PostgreSQL sequences are not transactional,
    // so rolled-back or failed inserts can consume a number. This is allowed by
    // the current numbering policy and avoids custom gapless numbering.
    private String nextNumber(String prefix, String sequence) {
        Long value = singleLong("SELECT nextval('" + sequence + "')");
        return prefix + "-" + LocalDate.now().format(DATE_COMPACT) + "-" + String.format("%06d", value);
    }

    private void validateNote(NoteRequest request, boolean validateTaxComponents) {
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.reason() == null || request.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Note amount and reason are required.");
        }
        if (!validateTaxComponents) {
            // Credit note tax values are ignored because tax is derived from the original invoice.
            return;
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

    private String singleString(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? null : String.valueOf(c);
    }

    private long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private BigDecimal singleBigDecimal(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        if (c == null) return BigDecimal.ZERO;
        if (c instanceof BigDecimal bd) return bd;
        return new BigDecimal(String.valueOf(c));
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private List<Tuple> queryTuplesWithParams(String sql, Object[] params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }
}
