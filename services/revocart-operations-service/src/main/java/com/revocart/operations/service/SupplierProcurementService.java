package com.revocart.operations.service;

import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.exception.ApiException;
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
public class SupplierProcurementService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> PAYMENT_METHODS = Set.of("BANK_TRANSFER", "UPI", "CHEQUE", "CASH", "CARD");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final JdbcTemplate jdbc;
    private final InventoryInternalClient inventoryClient;

    public SupplierProcurementService(JdbcTemplate jdbc, InventoryInternalClient inventoryClient) {
        this.jdbc = jdbc;
        this.inventoryClient = inventoryClient;
    }

    @Transactional
    public SupplierResponse createSupplier(UUID actorId, SupplierRequest request) {
        validateSupplier(request);
        String code = isBlank(request.supplierCode()) ? reference("SUP") : request.supplierCode().trim().toUpperCase(Locale.ROOT);
        Long exists = jdbc.queryForObject("SELECT COUNT(*) FROM suppliers WHERE supplier_code = ?", Long.class, code);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPPLIER_CODE_EXISTS", "Supplier code already exists.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO suppliers (id, supplier_code, name, contact_person, email, phone, address, gstin,
                    payment_terms, active, notes, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, ?, NOW(), NOW())
                """, id, code, request.name().trim(), blankToNull(request.contactPerson()), blankToNull(request.email()),
                blankToNull(request.phone()), blankToNull(request.address()), blankToNull(request.gstin()),
                blankToNull(request.paymentTerms()), blankToNull(request.notes()), actorId);
        return getSupplier(id);
    }

    @Transactional
    public SupplierResponse updateSupplier(UUID actorId, UUID supplierId, SupplierRequest request) {
        getSupplier(supplierId);
        validateSupplier(request);
        jdbc.update("""
                UPDATE suppliers SET name = ?, contact_person = ?, email = ?, phone = ?, address = ?, gstin = ?,
                    payment_terms = ?, notes = ?, updated_at = NOW() WHERE id = ?
                """, request.name().trim(), blankToNull(request.contactPerson()), blankToNull(request.email()),
                blankToNull(request.phone()), blankToNull(request.address()), blankToNull(request.gstin()),
                blankToNull(request.paymentTerms()), blankToNull(request.notes()), supplierId);
        return getSupplier(supplierId);
    }

    @Transactional
    public SupplierResponse setSupplierActive(UUID actorId, UUID supplierId, boolean active) {
        getSupplier(supplierId);
        jdbc.update("UPDATE suppliers SET active = ?, updated_at = NOW() WHERE id = ?", active, supplierId);
        return getSupplier(supplierId);
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> listSuppliers(String query) {
        if (isBlank(query)) {
            return jdbc.query("SELECT * FROM suppliers ORDER BY name", (rs, n) -> mapSupplier(rs));
        }
        String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return jdbc.query("""
                SELECT * FROM suppliers WHERE LOWER(name) LIKE ? OR LOWER(supplier_code) LIKE ?
                    OR LOWER(COALESCE(contact_person, '')) LIKE ? OR LOWER(COALESCE(phone, '')) LIKE ?
                ORDER BY name
                """, (rs, n) -> mapSupplier(rs), like, like, like, like);
    }

    @Transactional(readOnly = true)
    public SupplierResponse getSupplier(UUID id) {
        List<SupplierResponse> rows = jdbc.query("SELECT * FROM suppliers WHERE id = ?",
                (rs, n) -> mapSupplier(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND", "Supplier was not found.");
        }
        return rows.get(0);
    }

    public SupplierResponse getInternalSupplier(UUID id) {
        return getSupplier(id);
    }

    @Transactional
    public PurchaseOrderResponse createPurchaseOrder(UUID actorId, PurchaseOrderRequest request) {
        if (request == null || request.supplierId() == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Supplier and at least one purchase order item are required.");
        }
        SupplierResponse supplier = getSupplier(request.supplierId());
        if (!supplier.active()) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPPLIER_INACTIVE", "Supplier is not active.");
        }
        UUID poId = UUID.randomUUID();
        String poNumber = reference("RC-PO");
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        List<ItemPlan> plans = new ArrayList<>();
        for (ItemRequest item : request.items()) {
            if (item == null || isBlank(item.description()) || item.quantityOrdered() == null
                    || item.quantityOrdered() <= 0 || item.unitCost() == null
                    || item.unitCost().compareTo(BigDecimal.ZERO) < 0 || isBlank(item.deviceCategory())
                    || isBlank(item.brand()) || isBlank(item.model())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Each item needs description, device category, brand, model, positive quantity and non-negative unit cost.");
            }
            BigDecimal taxRate = item.taxRate() == null ? BigDecimal.ZERO : item.taxRate();
            if (taxRate.compareTo(BigDecimal.ZERO) < 0 || taxRate.compareTo(HUNDRED) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                        "Item tax rate must be between 0 and 100.");
            }
            BigDecimal lineTotal = item.unitCost().multiply(BigDecimal.valueOf(item.quantityOrdered()))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineTotal.multiply(taxRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);
            taxTotal = taxTotal.add(lineTax);
            plans.add(new ItemPlan(UUID.randomUUID(), item, lineTotal.setScale(2, RoundingMode.HALF_UP)));
        }
        BigDecimal shipping = request.shippingAmount() == null ? BigDecimal.ZERO : request.shippingAmount();
        if (shipping.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Shipping amount cannot be negative.");
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        taxTotal = taxTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(taxTotal).add(shipping).setScale(2, RoundingMode.HALF_UP);
        String currency = isBlank(request.currency()) ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT);
        LocalDate expected = parseDate(request.expectedDelivery());
        jdbc.update("""
                INSERT INTO purchase_orders (id, po_number, supplier_id, status, currency, subtotal, tax_amount,
                    shipping_amount, total_amount, expected_delivery, warehouse_id, notes, created_by, created_at, updated_at)
                VALUES (?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """, poId, poNumber, supplier.id(), currency, subtotal, taxTotal, shipping, total,
                expected == null ? null : java.sql.Date.valueOf(expected), request.warehouseId(),
                blankToNull(request.notes()), actorId);
        for (ItemPlan plan : plans) {
            ItemRequest item = plan.request();
            jdbc.update("""
                    INSERT INTO purchase_order_items (id, purchase_order_id, product_id, sku, description,
                        device_category, brand, model, condition_grade, serial_numbers, imei_numbers,
                        quantity_ordered, quantity_received, unit_cost, tax_rate, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, plan.id(), poId, item.productId(), blankToNull(item.sku()), item.description().trim(),
                    item.deviceCategory().trim(), item.brand().trim(), item.model().trim(),
                    blankToNull(item.conditionGrade()), joinList(item.serialNumbers()), joinList(item.imeiNumbers()),
                    item.quantityOrdered(), item.unitCost().setScale(2, RoundingMode.HALF_UP),
                    item.taxRate() == null ? BigDecimal.ZERO : item.taxRate(), plan.lineTotal());
        }
        return getPurchaseOrder(poId);
    }

    @Transactional
    public PurchaseOrderResponse approvePurchaseOrder(UUID actorId, UUID poId) {
        PurchaseOrderResponse current = getPurchaseOrder(poId);
        if (!"DRAFT".equals(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_TRANSITION",
                    "Only draft purchase orders can be approved.");
        }
        jdbc.update("""
                UPDATE purchase_orders SET status = 'APPROVED', approved_by = ?, approved_at = NOW(), updated_at = NOW()
                WHERE id = ? AND status = 'DRAFT'
                """, actorId, poId);
        return getPurchaseOrder(poId);
    }

    @Transactional
    public PurchaseOrderResponse cancelPurchaseOrder(UUID actorId, UUID poId) {
        PurchaseOrderResponse current = getPurchaseOrder(poId);
        if (Set.of("RECEIVED", "CANCELLED").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_TRANSITION",
                    "Purchase order cannot be cancelled in status " + current.status() + ".");
        }
        Long received = jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity_received), 0) FROM purchase_order_items WHERE purchase_order_id = ?",
                Long.class, poId);
        if (received != null && received > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PO_HAS_RECEIPTS",
                    "Purchase order with received quantities cannot be cancelled.");
        }
        jdbc.update("UPDATE purchase_orders SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?", poId);
        return getPurchaseOrder(poId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listPurchaseOrders(UUID supplierId, String status, UUID poId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (supplierId != null) {
            where.append(" AND supplier_id = ?");
            params.add(supplierId);
        }
        if (!isBlank(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_orders" + where, Long.class, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);
        List<PurchaseOrderResponse> content = jdbc.query(
                "SELECT * FROM purchase_orders" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> mapPurchaseOrder(rs), pageParams.toArray()).stream().map(this::withItems).toList();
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

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getPurchaseOrder(UUID poId) {
        List<PurchaseOrderResponse> rows = jdbc.query("SELECT * FROM purchase_orders WHERE id = ?",
                (rs, n) -> mapPurchaseOrder(rs), poId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND", "Purchase order was not found.");
        }
        return withItems(rows.get(0));
    }

    public ReceiptResponse receivePurchaseOrder(UUID actorId, UUID poId, ReceiveRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one receipt item is required.");
        }
        String key = isBlank(request.idempotencyKey()) ? null : request.idempotencyKey().trim();
        UUID receiptId;
        if (key != null) {
            List<Map<String, Object>> existing = jdbc.queryForList(
                    "SELECT * FROM purchase_order_receipts WHERE idempotency_key = ?", key);
            if (!existing.isEmpty()) {
                Map<String, Object> row = existing.get(0);
                if (!poId.equals(row.get("purchase_order_id"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used for another purchase order.");
                }
                receiptId = (UUID) row.get("id");
                String status = String.valueOf(row.get("status"));
                if ("POSTED".equals(status)) {
                    return getReceipt(receiptId);
                }
                if ("PROCESSING".equals(status)) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_IN_PROGRESS",
                            "This receipt is already being processed.");
                }
                int claimed = jdbc.update("""
                        UPDATE purchase_order_receipts SET status = 'PROCESSING', failure_reason = NULL
                        WHERE id = ? AND status IN ('PENDING', 'FAILED')
                        """, receiptId);
                if (claimed == 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_IN_PROGRESS",
                            "This receipt is already being processed.");
                }
                return processReceipt(actorId, poId, receiptId);
            }
        }
        PurchaseOrderResponse po = getPurchaseOrder(poId);
        if (!Set.of("APPROVED", "PARTIALLY_RECEIVED").contains(po.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PO_NOT_RECEIVABLE",
                    "Purchase order cannot receive stock in status " + po.status() + ".");
        }
        receiptId = UUID.randomUUID();
        String receiptReference = reference("RC-POR");
        jdbc.update("""
                INSERT INTO purchase_order_receipts (id, receipt_reference, purchase_order_id, idempotency_key,
                    status, received_by, received_at, notes)
                VALUES (?, ?, ?, ?, 'PROCESSING', ?, NOW(), ?)
                """, receiptId, receiptReference, poId, key, actorId, blankToNull(request.notes()));
        for (ReceiptItem item : request.items()) {
            if (item.purchaseOrderItemId() == null || item.quantityReceived() == null || item.quantityReceived() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid receipt item.");
            }
            jdbc.update("""
                    INSERT INTO purchase_order_receipt_items (id, receipt_id, purchase_order_item_id, quantity_received)
                    VALUES (?, ?, ?, ?)
                    """, UUID.randomUUID(), receiptId, item.purchaseOrderItemId(), item.quantityReceived());
        }
        return processReceipt(actorId, poId, receiptId);
    }

    private ReceiptResponse processReceipt(UUID actorId, UUID poId, UUID receiptId) {
        try {
            PurchaseOrderResponse po = getPurchaseOrder(poId);
            SupplierResponse supplier = getSupplier(po.supplierId());
            List<Map<String, Object>> receiptItems = jdbc.queryForList("""
                    SELECT ri.purchase_order_item_id, ri.quantity_received, poi.*
                    FROM purchase_order_receipt_items ri
                    JOIN purchase_order_items poi ON poi.id = ri.purchase_order_item_id
                    WHERE ri.receipt_id = ? AND poi.purchase_order_id = ?
                    """, receiptId, poId);
            if (receiptItems.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Receipt has no valid items.");
            }
            List<Map<String, Object>> inventoryItems = new ArrayList<>();
            for (Map<String, Object> row : receiptItems) {
                UUID itemId = (UUID) row.get("purchase_order_item_id");
                int qty = ((Number) row.get("quantity_received")).intValue();
                Integer ordered = jdbc.queryForObject(
                        "SELECT quantity_ordered FROM purchase_order_items WHERE id = ? AND purchase_order_id = ?",
                        Integer.class, itemId, poId);
                Integer alreadyReceived = jdbc.queryForObject(
                        "SELECT quantity_received FROM purchase_order_items WHERE id = ?", Integer.class, itemId);
                if (ordered == null || alreadyReceived == null || alreadyReceived + qty > ordered) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_QUANTITY_EXCEEDED",
                            "Receipt quantity exceeds the remaining ordered quantity.");
                }
                Map<String, Object> inv = new LinkedHashMap<>();
                inv.put("catalogProductId", row.get("product_id") == null ? null : row.get("product_id").toString());
                inv.put("sku", row.get("sku"));
                inv.put("deviceCategory", row.get("device_category"));
                inv.put("brand", row.get("brand"));
                inv.put("model", row.get("model"));
                inv.put("conditionGrade", row.get("condition_grade"));
                inv.put("quantity", qty);
                inv.put("unitCost", row.get("unit_cost"));
                inv.put("currency", po.currency());
                inv.put("serialNumbers", splitList((String) row.get("serial_numbers")));
                inv.put("imeiNumbers", splitList((String) row.get("imei_numbers")));
                inventoryItems.add(inv);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("supplierName", supplier.name());
            payload.put("invoiceReference", po.poNumber());
            payload.put("warehouseId", po.warehouseId() == null ? null : po.warehouseId().toString());
            payload.put("notes", "Purchase order receipt " + receiptId);
            payload.put("items", inventoryItems);
            inventoryClient.receiveSupplierStock(payload);

            for (Map<String, Object> row : receiptItems) {
                UUID itemId = (UUID) row.get("purchase_order_item_id");
                int qty = ((Number) row.get("quantity_received")).intValue();
                int updated = jdbc.update("""
                        UPDATE purchase_order_items
                        SET quantity_received = quantity_received + ?
                        WHERE id = ? AND purchase_order_id = ? AND quantity_received + ? <= quantity_ordered
                        """, qty, itemId, poId, qty);
                if (updated == 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_QUANTITY_EXCEEDED",
                            "Receipt quantity exceeds the remaining ordered quantity.");
                }
            }
            Integer remaining = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(quantity_ordered - quantity_received), 0)
                    FROM purchase_order_items WHERE purchase_order_id = ?
                    """, Integer.class, poId);
            String newStatus = remaining != null && remaining == 0 ? "RECEIVED" : "PARTIALLY_RECEIVED";
            jdbc.update("UPDATE purchase_orders SET status = ?, updated_at = NOW() WHERE id = ?", newStatus, poId);
            jdbc.update("""
                    UPDATE purchase_order_receipts SET status = 'POSTED', received_by = COALESCE(?, received_by)
                    WHERE id = ?
                    """, actorId, receiptId);
        } catch (RuntimeException ex) {
            jdbc.update("""
                    UPDATE purchase_order_receipts SET status = 'FAILED', failure_reason = ? WHERE id = ?
                    """, truncate(ex.getMessage(), 1000), receiptId);
            throw ex;
        }
        return getReceipt(receiptId);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getReceipt(UUID receiptId) {
        List<ReceiptRow> rows = jdbc.query("SELECT * FROM purchase_order_receipts WHERE id = ?",
                (rs, n) -> new ReceiptRow(rs.getObject("id", UUID.class), rs.getString("receipt_reference"),
                        rs.getObject("purchase_order_id", UUID.class), rs.getString("idempotency_key"),
                        rs.getString("status"), rs.getString("failure_reason"),
                        rs.getObject("received_by", UUID.class), toInstant(rs.getTimestamp("received_at")),
                        rs.getString("notes")), receiptId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RECEIPT_NOT_FOUND", "Purchase order receipt was not found.");
        }
        ReceiptRow row = rows.get(0);
        List<Map<String, Object>> items = jdbc.query("""
                SELECT purchase_order_item_id, quantity_received FROM purchase_order_receipt_items WHERE receipt_id = ?
                """, (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("purchaseOrderItemId", rs.getObject("purchase_order_item_id", UUID.class));
            m.put("quantityReceived", rs.getInt("quantity_received"));
            return m;
        }, receiptId);
        return new ReceiptResponse(row.id(), row.receiptReference(), row.purchaseOrderId(), row.idempotencyKey(),
                row.status(), row.failureReason(), row.receivedBy(), row.receivedAt(), row.notes(), items);
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> listReceipts(UUID poId) {
        getPurchaseOrder(poId);
        List<UUID> ids = jdbc.query(
                "SELECT id FROM purchase_order_receipts WHERE purchase_order_id = ? ORDER BY received_at DESC",
                (rs, n) -> rs.getObject("id", UUID.class), poId);
        return ids.stream().map(this::getReceipt).toList();
    }

    @Transactional
    public SupplierPaymentResponse recordSupplierPayment(UUID actorId, SupplierPaymentRequest request) {
        if (request == null || request.supplierId() == null || request.amount() == null
                || request.amount().compareTo(BigDecimal.ZERO) <= 0 || isBlank(request.method())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "Supplier, positive amount and payment method are required.");
        }
        getSupplier(request.supplierId());
        if (request.purchaseOrderId() != null) {
            PurchaseOrderResponse po = getPurchaseOrder(request.purchaseOrderId());
            if (!po.supplierId().equals(request.supplierId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SUPPLIER_MISMATCH",
                        "Purchase order does not belong to the selected supplier.");
            }
        }
        String method = request.method().trim().toUpperCase(Locale.ROOT);
        if (!PAYMENT_METHODS.contains(method)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD",
                    "Unsupported supplier payment method.");
        }
        UUID id = UUID.randomUUID();
        String reference = reference("RC-SUP-PAY");
        jdbc.update("""
                INSERT INTO supplier_payments (id, payment_reference, supplier_id, purchase_order_id, amount,
                    currency, method, provider_reference, status, paid_at, notes, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RECORDED', ?, ?, ?, NOW())
                """, id, reference, request.supplierId(), request.purchaseOrderId(),
                request.amount().setScale(2, RoundingMode.HALF_UP),
                isBlank(request.currency()) ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT),
                method, blankToNull(request.providerReference()),
                request.paidAt() == null ? Timestamp.from(Instant.now()) : Timestamp.from(request.paidAt()),
                blankToNull(request.notes()), actorId);
        return getSupplierPayment(id);
    }

    @Transactional
    public SupplierPaymentResponse reconcileSupplierPayment(UUID actorId, UUID paymentId, boolean reconcile) {
        SupplierPaymentResponse payment = getSupplierPayment(paymentId);
        if ("FAILED".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_FAILED", "Failed payment cannot be reconciled.");
        }
        jdbc.update("""
                UPDATE supplier_payments SET status = ?, reconciled_by = ?, reconciled_at = NOW() WHERE id = ?
                """, reconcile ? "RECONCILED" : "RECORDED", reconcile ? actorId : null, paymentId);
        return getSupplierPayment(paymentId);
    }

    @Transactional(readOnly = true)
    public SupplierPaymentResponse getSupplierPayment(UUID id) {
        List<SupplierPaymentResponse> rows = jdbc.query("SELECT * FROM supplier_payments WHERE id = ?",
                (rs, n) -> mapPayment(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SUPPLIER_PAYMENT_NOT_FOUND",
                    "Supplier payment was not found.");
        }
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<SupplierPaymentResponse> listSupplierPayments(UUID supplierId, UUID poId, String status) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (supplierId != null) {
            where.append(" AND supplier_id = ?");
            params.add(supplierId);
        }
        if (poId != null) {
            where.append(" AND purchase_order_id = ?");
            params.add(poId);
        }
        if (!isBlank(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        return jdbc.query("SELECT * FROM supplier_payments" + where + " ORDER BY paid_at DESC",
                (rs, n) -> mapPayment(rs), params.toArray());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> supplierHistory(UUID supplierId) {
        getSupplier(supplierId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("supplier", getSupplier(supplierId));
        result.put("purchaseOrders", listPurchaseOrders(supplierId, null, null, 0, 100));
        result.put("payments", listSupplierPayments(supplierId, null, null));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(String from, String to, UUID supplierId) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (fromDate != null) {
            where.append(" AND created_at >= ?");
            params.add(Timestamp.from(fromDate.atStartOfDay().toInstant(java.time.ZoneOffset.UTC)));
        }
        if (toDate != null) {
            where.append(" AND created_at < ?");
            params.add(Timestamp.from(toDate.plusDays(1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC)));
        }
        if (supplierId != null) {
            where.append(" AND supplier_id = ?");
            params.add(supplierId);
        }
        Map<String, Object> poSummary = jdbc.queryForObject("""
                SELECT COUNT(*) AS po_count, COALESCE(SUM(total_amount), 0) AS total_ordered_value
                FROM purchase_orders""" + where,
                (rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("purchaseOrderCount", rs.getLong("po_count"));
                    m.put("totalOrderedValue", rs.getBigDecimal("total_ordered_value"));
                    return m;
                }, params.toArray());
        Map<String, Object> paySummary = jdbc.queryForObject("""
                SELECT COUNT(*) AS payment_count,
                       COALESCE(SUM(CASE WHEN status IN ('RECORDED', 'RECONCILED') THEN amount ELSE 0 END), 0) AS paid_amount,
                       COALESCE(SUM(CASE WHEN status = 'RECONCILED' THEN amount ELSE 0 END), 0) AS reconciled_amount
                FROM supplier_payments""" + where,
                (rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("paymentCount", rs.getLong("payment_count"));
                    m.put("paidAmount", rs.getBigDecimal("paid_amount"));
                    m.put("reconciledAmount", rs.getBigDecimal("reconciled_amount"));
                    return m;
                }, params.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);
        result.put("supplierId", supplierId);
        result.putAll(poSummary == null ? Map.of() : poSummary);
        result.put("payments", paySummary == null ? Map.of() : paySummary);
        return result;
    }

    private PurchaseOrderResponse withItems(PurchaseOrderResponse po) {
        List<PurchaseOrderItemResponse> items = jdbc.query("""
                SELECT * FROM purchase_order_items WHERE purchase_order_id = ? ORDER BY description
                """, (rs, n) -> new PurchaseOrderItemResponse(rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getString("sku"), rs.getString("description"),
                rs.getString("device_category"), rs.getString("brand"), rs.getString("model"),
                rs.getString("condition_grade"), rs.getInt("quantity_ordered"), rs.getInt("quantity_received"),
                rs.getBigDecimal("unit_cost"), rs.getBigDecimal("tax_rate"), rs.getBigDecimal("line_total")), po.id());
        return new PurchaseOrderResponse(po.id(), po.poNumber(), po.supplierId(), po.status(), po.currency(),
                po.subtotal(), po.taxAmount(), po.shippingAmount(), po.totalAmount(), po.expectedDelivery(),
                po.warehouseId(), po.notes(), po.createdBy(), po.approvedBy(), po.approvedAt(), po.createdAt(),
                po.updatedAt(), items);
    }

    private SupplierResponse mapSupplier(ResultSet rs) throws SQLException {
        return new SupplierResponse(rs.getObject("id", UUID.class), rs.getString("supplier_code"),
                rs.getString("name"), rs.getString("contact_person"), rs.getString("email"),
                rs.getString("phone"), rs.getString("address"), rs.getString("gstin"),
                rs.getString("payment_terms"), rs.getBoolean("active"), rs.getString("notes"),
                toInstant(rs.getTimestamp("created_at")), toInstant(rs.getTimestamp("updated_at")));
    }

    private PurchaseOrderResponse mapPurchaseOrder(ResultSet rs) throws SQLException {
        return new PurchaseOrderResponse(rs.getObject("id", UUID.class), rs.getString("po_number"),
                rs.getObject("supplier_id", UUID.class), rs.getString("status"), rs.getString("currency"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("tax_amount"), rs.getBigDecimal("shipping_amount"),
                rs.getBigDecimal("total_amount"), rs.getObject("expected_delivery", LocalDate.class),
                rs.getObject("warehouse_id", UUID.class), rs.getString("notes"),
                rs.getObject("created_by", UUID.class), rs.getObject("approved_by", UUID.class),
                toInstant(rs.getTimestamp("approved_at")), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")), List.of());
    }

    private SupplierPaymentResponse mapPayment(ResultSet rs) throws SQLException {
        return new SupplierPaymentResponse(rs.getObject("id", UUID.class), rs.getString("payment_reference"),
                rs.getObject("supplier_id", UUID.class), rs.getObject("purchase_order_id", UUID.class),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("method"),
                rs.getString("provider_reference"), rs.getString("status"),
                toInstant(rs.getTimestamp("paid_at")), rs.getObject("reconciled_by", UUID.class),
                toInstant(rs.getTimestamp("reconciled_at")), rs.getString("notes"),
                toInstant(rs.getTimestamp("created_at")));
    }

    private void validateSupplier(SupplierRequest request) {
        if (request == null || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Supplier name is required.");
        }
    }

    private LocalDate parseDate(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must use ISO yyyy-MM-dd format.");
        }
    }

    private String joinList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return String.join(",", values.stream().filter(v -> v != null && !v.isBlank()).map(String::trim).toList());
    }

    private List<String> splitList(String value) {
        if (isBlank(value)) {
            return List.of();
        }
        return List.of(value.split(","));
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record ItemPlan(UUID id, ItemRequest request, BigDecimal lineTotal) {
    }

    private record ReceiptRow(UUID id, String receiptReference, UUID purchaseOrderId, String idempotencyKey,
                              String status, String failureReason, UUID receivedBy, Instant receivedAt, String notes) {
    }

    public record SupplierRequest(String supplierCode, String name, String contactPerson, String email,
                                  String phone, String address, String gstin, String paymentTerms, String notes) {
    }

    public record SupplierResponse(UUID id, String supplierCode, String name, String contactPerson,
                                   String email, String phone, String address, String gstin,
                                   String paymentTerms, boolean active, String notes, Instant createdAt,
                                   Instant updatedAt) {
    }

    public record ItemRequest(UUID productId, String sku, String description, String deviceCategory,
                              String brand, String model, String conditionGrade, List<String> serialNumbers,
                              List<String> imeiNumbers, Integer quantityOrdered, BigDecimal unitCost,
                              BigDecimal taxRate) {
    }

    public record PurchaseOrderRequest(UUID supplierId, String currency, BigDecimal shippingAmount,
                                       String expectedDelivery, UUID warehouseId, String notes,
                                       List<ItemRequest> items) {
    }

    public record PurchaseOrderItemResponse(UUID id, UUID productId, String sku, String description,
                                            String deviceCategory, String brand, String model,
                                            String conditionGrade, int quantityOrdered, int quantityReceived,
                                            BigDecimal unitCost, BigDecimal taxRate, BigDecimal lineTotal) {
    }

    public record PurchaseOrderResponse(UUID id, String poNumber, UUID supplierId, String status,
                                        String currency, BigDecimal subtotal, BigDecimal taxAmount,
                                        BigDecimal shippingAmount, BigDecimal totalAmount,
                                        LocalDate expectedDelivery, UUID warehouseId, String notes,
                                        UUID createdBy, UUID approvedBy, Instant approvedAt, Instant createdAt,
                                        Instant updatedAt, List<PurchaseOrderItemResponse> items) {
    }

    public record ReceiptItem(UUID purchaseOrderItemId, Integer quantityReceived) {
    }

    public record ReceiveRequest(String idempotencyKey, String notes, List<ReceiptItem> items) {
    }

    public record ReceiptResponse(UUID id, String receiptReference, UUID purchaseOrderId, String idempotencyKey,
                                  String status, String failureReason, UUID receivedBy, Instant receivedAt,
                                  String notes, List<Map<String, Object>> items) {
    }

    public record SupplierPaymentRequest(UUID supplierId, UUID purchaseOrderId, BigDecimal amount,
                                         String currency, String method, String providerReference,
                                         Instant paidAt, String notes) {
    }

    public record SupplierPaymentResponse(UUID id, String paymentReference, UUID supplierId, UUID purchaseOrderId,
                                          BigDecimal amount, String currency, String method,
                                          String providerReference, String status, Instant paidAt,
                                          UUID reconciledBy, Instant reconciledAt, String notes,
                                          Instant createdAt) {
    }
}
