package com.revocart.operations.repository;

import com.revocart.operations.dto.request.ItemRequest;
import com.revocart.operations.dto.request.PurchaseOrderRequest;
import com.revocart.operations.dto.request.ReceiveRequest;
import com.revocart.operations.dto.request.SupplierPaymentRequest;
import com.revocart.operations.dto.request.SupplierRequest;
import com.revocart.operations.dto.response.PurchaseOrderItemResponse;
import com.revocart.operations.dto.response.PurchaseOrderResponse;
import com.revocart.operations.dto.response.ReceiptItem;
import com.revocart.operations.dto.response.ReceiptResponse;
import com.revocart.operations.dto.response.SupplierPaymentResponse;
import com.revocart.operations.dto.response.SupplierResponse;

import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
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

@Service
public class SupplierProcurementRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> PAYMENT_METHODS = Set.of("BANK_TRANSFER", "UPI", "CHEQUE", "CASH", "CARD");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final EntityManager em;
    private final InventoryInternalClient inventoryClient;

    public SupplierProcurementRepository(EntityManager em, InventoryInternalClient inventoryClient) {
        this.em = em;
        this.inventoryClient = inventoryClient;
    }

    @Transactional
    public SupplierResponse createSupplier(UUID actorId, SupplierRequest request) {
        validateSupplier(request);
        String code = isBlank(request.supplierCode()) ? reference("SUP") : request.supplierCode().trim().toUpperCase(Locale.ROOT);
        Long exists = singleLong("SELECT COUNT(*) FROM suppliers WHERE supplier_code = ?", code);
        if (exists != null && exists > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPPLIER_CODE_EXISTS", "Supplier code already exists.");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("""
                INSERT INTO suppliers (id, supplier_code, name, contact_person, email, phone, address, gstin,
                    payment_terms, active, notes, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, id).setParameter(2, code).setParameter(3, request.name().trim())
                .setParameter(4, blankToNull(request.contactPerson())).setParameter(5, blankToNull(request.email()))
                .setParameter(6, blankToNull(request.phone())).setParameter(7, blankToNull(request.address()))
                .setParameter(8, blankToNull(request.gstin())).setParameter(9, blankToNull(request.paymentTerms()))
                .setParameter(10, blankToNull(request.notes())).setParameter(11, actorId).executeUpdate();
        return getSupplier(id);
    }

    @Transactional
    public SupplierResponse updateSupplier(UUID actorId, UUID supplierId, SupplierRequest request) {
        getSupplier(supplierId);
        validateSupplier(request);
        em.createNativeQuery("""
                UPDATE suppliers SET name = ?, contact_person = ?, email = ?, phone = ?, address = ?, gstin = ?,
                    payment_terms = ?, notes = ?, updated_at = NOW() WHERE id = ?
                """)
                .setParameter(1, request.name().trim()).setParameter(2, blankToNull(request.contactPerson()))
                .setParameter(3, blankToNull(request.email())).setParameter(4, blankToNull(request.phone()))
                .setParameter(5, blankToNull(request.address())).setParameter(6, blankToNull(request.gstin()))
                .setParameter(7, blankToNull(request.paymentTerms())).setParameter(8, blankToNull(request.notes()))
                .setParameter(9, supplierId).executeUpdate();
        return getSupplier(supplierId);
    }

    @Transactional
    public SupplierResponse setSupplierActive(UUID actorId, UUID supplierId, boolean active) {
        getSupplier(supplierId);
        em.createNativeQuery("UPDATE suppliers SET active = ?, updated_at = NOW() WHERE id = ?")
                .setParameter(1, active).setParameter(2, supplierId).executeUpdate();
        return getSupplier(supplierId);
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> listSuppliers(String query) {
        List<Tuple> rows;
        if (isBlank(query)) {
            rows = queryTuples("SELECT * FROM suppliers ORDER BY name");
        } else {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            rows = queryTuples("""
                    SELECT * FROM suppliers WHERE LOWER(name) LIKE ? OR LOWER(supplier_code) LIKE ?
                        OR LOWER(COALESCE(contact_person, '')) LIKE ? OR LOWER(COALESCE(phone, '')) LIKE ?
                    ORDER BY name
                    """, like, like, like, like);
        }
        List<SupplierResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapSupplier(t));
        return result;
    }

    @Transactional(readOnly = true)
    public SupplierResponse getSupplier(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM suppliers WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND", "Supplier was not found.");
        }
        return mapSupplier(rows.get(0));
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
        em.createNativeQuery("""
                INSERT INTO purchase_orders (id, po_number, supplier_id, status, currency, subtotal, tax_amount,
                    shipping_amount, total_amount, expected_delivery, warehouse_id, notes, created_by, created_at, updated_at)
                VALUES (?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """)
                .setParameter(1, poId).setParameter(2, poNumber).setParameter(3, supplier.id())
                .setParameter(4, currency).setParameter(5, subtotal).setParameter(6, taxTotal)
                .setParameter(7, shipping).setParameter(8, total)
                .setParameter(9, expected == null ? null : Date.valueOf(expected))
                .setParameter(10, request.warehouseId()).setParameter(11, blankToNull(request.notes()))
                .setParameter(12, actorId).executeUpdate();
        for (ItemPlan plan : plans) {
            ItemRequest item = plan.request();
            em.createNativeQuery("""
                    INSERT INTO purchase_order_items (id, purchase_order_id, product_id, sku, description,
                        device_category, brand, model, condition_grade, serial_numbers, imei_numbers,
                        quantity_ordered, quantity_received, unit_cost, tax_rate, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """)
                    .setParameter(1, plan.id()).setParameter(2, poId).setParameter(3, item.productId())
                    .setParameter(4, blankToNull(item.sku())).setParameter(5, item.description().trim())
                    .setParameter(6, item.deviceCategory().trim()).setParameter(7, item.brand().trim())
                    .setParameter(8, item.model().trim()).setParameter(9, blankToNull(item.conditionGrade()))
                    .setParameter(10, joinList(item.serialNumbers())).setParameter(11, joinList(item.imeiNumbers()))
                    .setParameter(12, item.quantityOrdered())
                    .setParameter(13, item.unitCost().setScale(2, RoundingMode.HALF_UP))
                    .setParameter(14, item.taxRate() == null ? BigDecimal.ZERO : item.taxRate())
                    .setParameter(15, plan.lineTotal()).executeUpdate();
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
        em.createNativeQuery("""
                UPDATE purchase_orders SET status = 'APPROVED', approved_by = ?, approved_at = NOW(), updated_at = NOW()
                WHERE id = ? AND status = 'DRAFT'
                """).setParameter(1, actorId).setParameter(2, poId).executeUpdate();
        return getPurchaseOrder(poId);
    }

    @Transactional
    public PurchaseOrderResponse cancelPurchaseOrder(UUID actorId, UUID poId) {
        PurchaseOrderResponse current = getPurchaseOrder(poId);
        if (Set.of("RECEIVED", "CANCELLED").contains(current.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_PO_TRANSITION",
                    "Purchase order cannot be cancelled in status " + current.status() + ".");
        }
        Long received = singleLong("SELECT COALESCE(SUM(quantity_received), 0) FROM purchase_order_items WHERE purchase_order_id = ?",
                poId);
        if (received != null && received > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PO_HAS_RECEIPTS",
                    "Purchase order with received quantities cannot be cancelled.");
        }
        em.createNativeQuery("UPDATE purchase_orders SET status = 'CANCELLED', updated_at = NOW() WHERE id = ?")
                .setParameter(1, poId).executeUpdate();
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
        Long total = singleLong("SELECT COUNT(*) FROM purchase_orders" + where, params.toArray());
        long totalElements = total == null ? 0 : total;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize); pageParams.add(safePage * safeSize);
        Query q = em.createNativeQuery("SELECT * FROM purchase_orders" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                Tuple.class);
        for (int i = 0; i < pageParams.size(); i++) q.setParameter(i + 1, pageParams.get(i));
        List<Tuple> rows = q.getResultList();
        List<PurchaseOrderResponse> content = new ArrayList<>();
        for (Tuple t : rows) {
            PurchaseOrderResponse base = mapPurchaseOrder(t);
            content.add(withItems(base));
        }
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
        List<Tuple> rows = queryTuples("SELECT * FROM purchase_orders WHERE id = ?", poId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND", "Purchase order was not found.");
        }
        return withItems(mapPurchaseOrder(rows.get(0)));
    }

    public ReceiptResponse receivePurchaseOrder(UUID actorId, UUID poId, ReceiveRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "At least one receipt item is required.");
        }
        String key = isBlank(request.idempotencyKey()) ? null : request.idempotencyKey().trim();
        UUID receiptId;
        if (key != null) {
            List<Tuple> existing = queryTuples("SELECT * FROM purchase_order_receipts WHERE idempotency_key = ?", key);
            if (!existing.isEmpty()) {
                Tuple row = existing.get(0);
                if (!poId.equals(row.get("purchase_order_id", UUID.class))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency key was already used for another purchase order.");
                }
                receiptId = row.get("id", UUID.class);
                String status = row.get("status", String.class);
                if ("POSTED".equals(status)) {
                    return getReceipt(receiptId);
                }
                if ("PROCESSING".equals(status)) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_IN_PROGRESS",
                            "This receipt is already being processed.");
                }
                int claimed = em.createNativeQuery("""
                        UPDATE purchase_order_receipts SET status = 'PROCESSING', failure_reason = NULL
                        WHERE id = ? AND status IN ('PENDING', 'FAILED')
                        """).setParameter(1, receiptId).executeUpdate();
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
        em.createNativeQuery("""
                INSERT INTO purchase_order_receipts (id, receipt_reference, purchase_order_id, idempotency_key,
                    status, received_by, received_at, notes)
                VALUES (?, ?, ?, ?, 'PROCESSING', ?, NOW(), ?)
                """)
                .setParameter(1, receiptId).setParameter(2, receiptReference).setParameter(3, poId)
                .setParameter(4, key).setParameter(5, actorId).setParameter(6, blankToNull(request.notes()))
                .executeUpdate();
        for (ReceiptItem item : request.items()) {
            if (item.purchaseOrderItemId() == null || item.quantityReceived() == null || item.quantityReceived() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid receipt item.");
            }
            em.createNativeQuery("""
                    INSERT INTO purchase_order_receipt_items (id, receipt_id, purchase_order_item_id, quantity_received)
                    VALUES (?, ?, ?, ?)
                    """)
                    .setParameter(1, UUID.randomUUID()).setParameter(2, receiptId)
                    .setParameter(3, item.purchaseOrderItemId()).setParameter(4, item.quantityReceived())
                    .executeUpdate();
        }
        return processReceipt(actorId, poId, receiptId);
    }

    private ReceiptResponse processReceipt(UUID actorId, UUID poId, UUID receiptId) {
        try {
            PurchaseOrderResponse po = getPurchaseOrder(poId);
            SupplierResponse supplier = getSupplier(po.supplierId());
            List<Tuple> receiptItems = queryTuples("""
                    SELECT ri.purchase_order_item_id, ri.quantity_received, poi.*
                    FROM purchase_order_receipt_items ri
                    JOIN purchase_order_items poi ON poi.id = ri.purchase_order_item_id
                    WHERE ri.receipt_id = ? AND poi.purchase_order_id = ?
                    """, receiptId, poId);
            if (receiptItems.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Receipt has no valid items.");
            }
            List<Map<String, Object>> inventoryItems = new ArrayList<>();
            for (Tuple row : receiptItems) {
                UUID itemId = row.get("purchase_order_item_id", UUID.class);
                int qty = ((Number) row.get("quantity_received")).intValue();
                Integer ordered = singleInt("SELECT quantity_ordered FROM purchase_order_items WHERE id = ? AND purchase_order_id = ?",
                        itemId, poId);
                Integer alreadyReceived = singleInt("SELECT quantity_received FROM purchase_order_items WHERE id = ?", itemId);
                if (ordered == null || alreadyReceived == null || alreadyReceived + qty > ordered) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_QUANTITY_EXCEEDED",
                            "Receipt quantity exceeds the remaining ordered quantity.");
                }
                Map<String, Object> inv = new LinkedHashMap<>();
                inv.put("catalogProductId", row.get("product_id") == null ? null : row.get("product_id").toString());
                inv.put("sku", row.get("sku", String.class));
                inv.put("deviceCategory", row.get("device_category", String.class));
                inv.put("brand", row.get("brand", String.class));
                inv.put("model", row.get("model", String.class));
                inv.put("conditionGrade", row.get("condition_grade", String.class));
                inv.put("quantity", qty);
                inv.put("unitCost", row.get("unit_cost"));
                inv.put("currency", po.currency());
                inv.put("serialNumbers", splitList(row.get("serial_numbers", String.class)));
                inv.put("imeiNumbers", splitList(row.get("imei_numbers", String.class)));
                inventoryItems.add(inv);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("supplierName", supplier.name());
            payload.put("invoiceReference", po.poNumber());
            payload.put("warehouseId", po.warehouseId() == null ? null : po.warehouseId().toString());
            payload.put("notes", "Purchase order receipt " + receiptId);
            payload.put("items", inventoryItems);
            inventoryClient.receiveSupplierStock(payload);

            for (Tuple row : receiptItems) {
                UUID itemId = row.get("purchase_order_item_id", UUID.class);
                int qty = ((Number) row.get("quantity_received")).intValue();
                int updated = em.createNativeQuery("""
                        UPDATE purchase_order_items
                        SET quantity_received = quantity_received + ?
                        WHERE id = ? AND purchase_order_id = ? AND quantity_received + ? <= quantity_ordered
                        """)
                        .setParameter(1, qty).setParameter(2, itemId).setParameter(3, poId).setParameter(4, qty)
                        .executeUpdate();
                if (updated == 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "RECEIPT_QUANTITY_EXCEEDED",
                            "Receipt quantity exceeds the remaining ordered quantity.");
                }
            }
            Integer remaining = singleInt("""
                    SELECT COALESCE(SUM(quantity_ordered - quantity_received), 0)
                    FROM purchase_order_items WHERE purchase_order_id = ?
                    """, poId);
            String newStatus = remaining != null && remaining == 0 ? "RECEIVED" : "PARTIALLY_RECEIVED";
            em.createNativeQuery("UPDATE purchase_orders SET status = ?, updated_at = NOW() WHERE id = ?")
                    .setParameter(1, newStatus).setParameter(2, poId).executeUpdate();
            em.createNativeQuery("""
                    UPDATE purchase_order_receipts SET status = 'POSTED', received_by = COALESCE(?, received_by)
                    WHERE id = ?
                    """).setParameter(1, actorId).setParameter(2, receiptId).executeUpdate();
        } catch (RuntimeException ex) {
            em.createNativeQuery("""
                    UPDATE purchase_order_receipts SET status = 'FAILED', failure_reason = ? WHERE id = ?
                    """).setParameter(1, truncate(ex.getMessage(), 1000)).setParameter(2, receiptId).executeUpdate();
            throw ex;
        }
        return getReceipt(receiptId);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getReceipt(UUID receiptId) {
        List<Tuple> rows = queryTuples("SELECT * FROM purchase_order_receipts WHERE id = ?", receiptId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RECEIPT_NOT_FOUND", "Purchase order receipt was not found.");
        }
        Tuple row = rows.get(0);
        ReceiptRow rr = new ReceiptRow(row.get("id", UUID.class), row.get("receipt_reference", String.class),
                row.get("purchase_order_id", UUID.class), row.get("idempotency_key", String.class),
                row.get("status", String.class), row.get("failure_reason", String.class),
                row.get("received_by", UUID.class), toInstant(row.get("received_at")),
                row.get("notes", String.class));
        List<Tuple> itemRows = queryTuples("SELECT purchase_order_item_id, quantity_received FROM purchase_order_receipt_items WHERE receipt_id = ?",
                receiptId);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Tuple ir : itemRows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("purchaseOrderItemId", ir.get("purchase_order_item_id", UUID.class));
            m.put("quantityReceived", ((Number) ir.get("quantity_received")).intValue());
            items.add(m);
        }
        return new ReceiptResponse(rr.id(), rr.receiptReference(), rr.purchaseOrderId(), rr.idempotencyKey(),
                rr.status(), rr.failureReason(), rr.receivedBy(), rr.receivedAt(), rr.notes(), items);
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> listReceipts(UUID poId) {
        getPurchaseOrder(poId);
        List<UUID> ids = queryUuids("SELECT id FROM purchase_order_receipts WHERE purchase_order_id = ? ORDER BY received_at DESC",
                poId);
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
        em.createNativeQuery("""
                INSERT INTO supplier_payments (id, payment_reference, supplier_id, purchase_order_id, amount,
                    currency, method, provider_reference, status, paid_at, notes, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RECORDED', ?, ?, ?, NOW())
                """)
                .setParameter(1, id).setParameter(2, reference).setParameter(3, request.supplierId())
                .setParameter(4, request.purchaseOrderId())
                .setParameter(5, request.amount().setScale(2, RoundingMode.HALF_UP))
                .setParameter(6, isBlank(request.currency()) ? "INR" : request.currency().trim().toUpperCase(Locale.ROOT))
                .setParameter(7, method).setParameter(8, blankToNull(request.providerReference()))
                .setParameter(9, request.paidAt() == null ? Timestamp.from(Instant.now()) : Timestamp.from(request.paidAt()))
                .setParameter(10, blankToNull(request.notes())).setParameter(11, actorId).executeUpdate();
        return getSupplierPayment(id);
    }

    @Transactional
    public SupplierPaymentResponse reconcileSupplierPayment(UUID actorId, UUID paymentId, boolean reconcile) {
        SupplierPaymentResponse payment = getSupplierPayment(paymentId);
        if ("FAILED".equals(payment.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_FAILED", "Failed payment cannot be reconciled.");
        }
        em.createNativeQuery("""
                UPDATE supplier_payments SET status = ?, reconciled_by = ?, reconciled_at = NOW() WHERE id = ?
                """)
                .setParameter(1, reconcile ? "RECONCILED" : "RECORDED")
                .setParameter(2, reconcile ? actorId : null).setParameter(3, paymentId).executeUpdate();
        return getSupplierPayment(paymentId);
    }

    @Transactional(readOnly = true)
    public SupplierPaymentResponse getSupplierPayment(UUID id) {
        List<Tuple> rows = queryTuples("SELECT * FROM supplier_payments WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SUPPLIER_PAYMENT_NOT_FOUND",
                    "Supplier payment was not found.");
        }
        return mapPayment(rows.get(0));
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
        List<Tuple> rows = queryTuples("SELECT * FROM supplier_payments" + where + " ORDER BY paid_at DESC", params.toArray());
        List<SupplierPaymentResponse> result = new ArrayList<>();
        for (Tuple t : rows) result.add(mapPayment(t));
        return result;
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
        Tuple poSummary = singleTuple("""
                SELECT COUNT(*) AS po_count, COALESCE(SUM(total_amount), 0) AS total_ordered_value
                FROM purchase_orders""" + where, params.toArray());
        Tuple paySummary = singleTuple("""
                SELECT COUNT(*) AS payment_count,
                       COALESCE(SUM(CASE WHEN status IN ('RECORDED', 'RECONCILED') THEN amount ELSE 0 END), 0) AS paid_amount,
                       COALESCE(SUM(CASE WHEN status = 'RECONCILED' THEN amount ELSE 0 END), 0) AS reconciled_amount
                FROM supplier_payments""" + where, params.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);
        result.put("supplierId", supplierId);
        if (poSummary != null) {
            result.put("purchaseOrderCount", poSummary.get("po_count"));
            result.put("totalOrderedValue", poSummary.get("total_ordered_value"));
        }
        Map<String, Object> pay = new LinkedHashMap<>();
        if (paySummary != null) {
            pay.put("paymentCount", paySummary.get("payment_count"));
            pay.put("paidAmount", paySummary.get("paid_amount"));
            pay.put("reconciledAmount", paySummary.get("reconciled_amount"));
        }
        result.put("payments", pay);
        return result;
    }

    private PurchaseOrderResponse withItems(PurchaseOrderResponse po) {
        List<Tuple> rows = queryTuples("SELECT * FROM purchase_order_items WHERE purchase_order_id = ? ORDER BY description",
                po.id());
        List<PurchaseOrderItemResponse> items = new ArrayList<>();
        for (Tuple t : rows) {
            items.add(new PurchaseOrderItemResponse(t.get("id", UUID.class), t.get("product_id", UUID.class),
                    t.get("sku", String.class), t.get("description", String.class), t.get("device_category", String.class),
                    t.get("brand", String.class), t.get("model", String.class), t.get("condition_grade", String.class),
                    ((Number) t.get("quantity_ordered")).intValue(), ((Number) t.get("quantity_received")).intValue(),
                    t.get("unit_cost", BigDecimal.class), t.get("tax_rate", BigDecimal.class),
                    t.get("line_total", BigDecimal.class)));
        }
        return new PurchaseOrderResponse(po.id(), po.poNumber(), po.supplierId(), po.status(), po.currency(),
                po.subtotal(), po.taxAmount(), po.shippingAmount(), po.totalAmount(), po.expectedDelivery(),
                po.warehouseId(), po.notes(), po.createdBy(), po.approvedBy(), po.approvedAt(), po.createdAt(),
                po.updatedAt(), items);
    }

    private SupplierResponse mapSupplier(Tuple t) {
        return new SupplierResponse(t.get("id", UUID.class), t.get("supplier_code", String.class),
                t.get("name", String.class), t.get("contact_person", String.class), t.get("email", String.class),
                t.get("phone", String.class), t.get("address", String.class), t.get("gstin", String.class),
                t.get("payment_terms", String.class), Boolean.TRUE.equals(t.get("active")),
                t.get("notes", String.class), toInstant(t.get("created_at")), toInstant(t.get("updated_at")));
    }

    private PurchaseOrderResponse mapPurchaseOrder(Tuple t) {
        return new PurchaseOrderResponse(t.get("id", UUID.class), t.get("po_number", String.class),
                t.get("supplier_id", UUID.class), t.get("status", String.class), t.get("currency", String.class),
                t.get("subtotal", BigDecimal.class), t.get("tax_amount", BigDecimal.class),
                t.get("shipping_amount", BigDecimal.class), t.get("total_amount", BigDecimal.class),
                t.get("expected_delivery", LocalDate.class), t.get("warehouse_id", UUID.class),
                t.get("notes", String.class), t.get("created_by", UUID.class), t.get("approved_by", UUID.class),
                toInstant(t.get("approved_at")), toInstant(t.get("created_at")), toInstant(t.get("updated_at")),
                List.of());
    }

    private SupplierPaymentResponse mapPayment(Tuple t) {
        return new SupplierPaymentResponse(t.get("id", UUID.class), t.get("payment_reference", String.class),
                t.get("supplier_id", UUID.class), t.get("purchase_order_id", UUID.class),
                t.get("amount", BigDecimal.class), t.get("currency", String.class), t.get("method", String.class),
                t.get("provider_reference", String.class), t.get("status", String.class),
                toInstant(t.get("paid_at")), t.get("reconciled_by", UUID.class), toInstant(t.get("reconciled_at")),
                t.get("notes", String.class), toInstant(t.get("created_at")));
    }

    private void validateSupplier(SupplierRequest request) {
        if (request == null || isBlank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Supplier name is required.");
        }
    }

    private LocalDate parseDate(String value) {
        if (isBlank(value)) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Date must use ISO yyyy-MM-dd format.");
        }
    }

    private String joinList(List<String> values) {
        if (values == null || values.isEmpty()) return null;
        return String.join(",", values.stream().filter(v -> v != null && !v.isBlank()).map(String::trim).toList());
    }

    private List<String> splitList(String value) {
        if (isBlank(value)) return List.of();
        return List.of(value.split(","));
    }

    private String reference(String prefix) {
        return prefix + "-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }

    private long singleLong(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0L : ((Number) c).longValue();
    }

    private int singleInt(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        Object c = q.getSingleResult();
        return c == null ? 0 : ((Number) c).intValue();
    }

    @SuppressWarnings("unchecked")
    private Tuple singleTuple(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        List<Tuple> rows = q.getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> queryTuples(String sql, Object... params) {
        Query q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        return q.getResultList();
    }

    @SuppressWarnings("unchecked")
    private List<UUID> queryUuids(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) q.setParameter(i + 1, params[i]);
        List<Object> rows = q.getResultList();
        List<UUID> result = new ArrayList<>();
        for (Object o : rows) {
            if (o instanceof UUID u) result.add(u);
            else if (o instanceof Object[] arr && arr.length > 0 && arr[0] instanceof UUID u) result.add(u);
        }
        return result;
    }

    private record ItemPlan(UUID id, ItemRequest request, BigDecimal lineTotal) {
    }

    private record ReceiptRow(UUID id, String receiptReference, UUID purchaseOrderId, String idempotencyKey,
                              String status, String failureReason, UUID receivedBy, Instant receivedAt, String notes) {
    }
}
