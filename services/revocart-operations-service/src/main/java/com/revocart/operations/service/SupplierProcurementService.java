package com.revocart.operations.service;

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

public interface SupplierProcurementService {

    public SupplierResponse createSupplier(UUID actorId, SupplierRequest request);

    public SupplierResponse updateSupplier(UUID actorId, UUID supplierId, SupplierRequest request);

    public SupplierResponse setSupplierActive(UUID actorId, UUID supplierId, boolean active);

    public List<SupplierResponse> listSuppliers(String query);

    public SupplierResponse getSupplier(UUID id);

    public SupplierResponse getInternalSupplier(UUID id);

    public PurchaseOrderResponse createPurchaseOrder(UUID actorId, PurchaseOrderRequest request);

    public PurchaseOrderResponse approvePurchaseOrder(UUID actorId, UUID poId);

    public PurchaseOrderResponse cancelPurchaseOrder(UUID actorId, UUID poId);

    public Map<String, Object> listPurchaseOrders(UUID supplierId, String status, UUID poId, int page, int size);

    public PurchaseOrderResponse getPurchaseOrder(UUID poId);

    public ReceiptResponse receivePurchaseOrder(UUID actorId, UUID poId, ReceiveRequest request);

    public ReceiptResponse getReceipt(UUID receiptId);

    public List<ReceiptResponse> listReceipts(UUID poId);

    public SupplierPaymentResponse recordSupplierPayment(UUID actorId, SupplierPaymentRequest request);

    public SupplierPaymentResponse reconcileSupplierPayment(UUID actorId, UUID paymentId, boolean reconcile);

    public SupplierPaymentResponse getSupplierPayment(UUID id);

    public List<SupplierPaymentResponse> listSupplierPayments(UUID supplierId, UUID poId, String status);

    public Map<String, Object> supplierHistory(UUID supplierId);

    public Map<String, Object> report(String from, String to, UUID supplierId);

}
