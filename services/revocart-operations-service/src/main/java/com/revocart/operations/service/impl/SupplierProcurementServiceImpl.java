package com.revocart.operations.service.impl;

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

import com.revocart.operations.repository.SupplierProcurementRepository;
import com.revocart.operations.service.SupplierProcurementService;
import org.springframework.stereotype.Service;

@Service
public class SupplierProcurementServiceImpl implements SupplierProcurementService {

    private final SupplierProcurementRepository repository;

    public SupplierProcurementServiceImpl(SupplierProcurementRepository repository) {
        this.repository = repository;
    }

    @Override
    public SupplierResponse createSupplier(UUID actorId, SupplierRequest request) {
            return repository.createSupplier(actorId, request);
        }

    @Override
    public SupplierResponse updateSupplier(UUID actorId, UUID supplierId, SupplierRequest request) {
            return repository.updateSupplier(actorId, supplierId, request);
        }

    @Override
    public SupplierResponse setSupplierActive(UUID actorId, UUID supplierId, boolean active) {
            return repository.setSupplierActive(actorId, supplierId, active);
        }

    @Override
    public List<SupplierResponse> listSuppliers(String query) {
            return repository.listSuppliers(query);
        }

    @Override
    public SupplierResponse getSupplier(UUID id) {
            return repository.getSupplier(id);
        }

    @Override
    public SupplierResponse getInternalSupplier(UUID id) {
            return repository.getInternalSupplier(id);
        }

    @Override
    public PurchaseOrderResponse createPurchaseOrder(UUID actorId, PurchaseOrderRequest request) {
            return repository.createPurchaseOrder(actorId, request);
        }

    @Override
    public PurchaseOrderResponse approvePurchaseOrder(UUID actorId, UUID poId) {
            return repository.approvePurchaseOrder(actorId, poId);
        }

    @Override
    public PurchaseOrderResponse cancelPurchaseOrder(UUID actorId, UUID poId) {
            return repository.cancelPurchaseOrder(actorId, poId);
        }

    @Override
    public Map<String, Object> listPurchaseOrders(UUID supplierId, String status, UUID poId, int page, int size) {
            return repository.listPurchaseOrders(supplierId, status, poId, page, size);
        }

    @Override
    public PurchaseOrderResponse getPurchaseOrder(UUID poId) {
            return repository.getPurchaseOrder(poId);
        }

    @Override
    public ReceiptResponse receivePurchaseOrder(UUID actorId, UUID poId, ReceiveRequest request) {
            return repository.receivePurchaseOrder(actorId, poId, request);
        }

    @Override
    public ReceiptResponse getReceipt(UUID receiptId) {
            return repository.getReceipt(receiptId);
        }

    @Override
    public List<ReceiptResponse> listReceipts(UUID poId) {
            return repository.listReceipts(poId);
        }

    @Override
    public SupplierPaymentResponse recordSupplierPayment(UUID actorId, SupplierPaymentRequest request) {
            return repository.recordSupplierPayment(actorId, request);
        }

    @Override
    public SupplierPaymentResponse reconcileSupplierPayment(UUID actorId, UUID paymentId, boolean reconcile) {
            return repository.reconcileSupplierPayment(actorId, paymentId, reconcile);
        }

    @Override
    public SupplierPaymentResponse getSupplierPayment(UUID id) {
            return repository.getSupplierPayment(id);
        }

    @Override
    public List<SupplierPaymentResponse> listSupplierPayments(UUID supplierId, UUID poId, String status) {
            return repository.listSupplierPayments(supplierId, poId, status);
        }

    @Override
    public Map<String, Object> supplierHistory(UUID supplierId) {
            return repository.supplierHistory(supplierId);
        }

    @Override
    public Map<String, Object> report(String from, String to, UUID supplierId) {
            return repository.report(from, to, supplierId);
        }

}
