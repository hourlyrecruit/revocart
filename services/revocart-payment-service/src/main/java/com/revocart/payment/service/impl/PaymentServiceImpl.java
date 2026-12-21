package com.revocart.payment.service.impl;

import com.revocart.payment.dto.request.CreatePaymentRequest;
import com.revocart.payment.dto.request.CreateRefundRequest;
import com.revocart.payment.dto.request.InternalRefundRequest;
import com.revocart.payment.dto.request.SellingPaymentRecordRequest;
import com.revocart.payment.dto.request.UpdateRefundStatusRequest;
import com.revocart.payment.dto.request.VerifyPaymentRequest;
import com.revocart.payment.dto.response.AdminPaymentRow;
import com.revocart.payment.dto.response.PaymentAuditResponse;
import com.revocart.payment.dto.response.PageResponse;
import com.revocart.payment.dto.response.PurchasePaymentResponse;
import com.revocart.payment.dto.response.RefundResponse;
import com.revocart.payment.dto.response.SellingPaymentResponse;
import com.revocart.payment.repository.PaymentRepository;
import com.revocart.payment.service.PaymentService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository repository;

    public PaymentServiceImpl(PaymentRepository repository) {
        this.repository = repository;
    }

    @Override
    public PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request) {
        return repository.createPurchasePayment(userId, request);
    }

    @Override
    public PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request, String idempotencyKey) {
        return repository.createPurchasePayment(userId, request, idempotencyKey);
    }

    @Override
    public PurchasePaymentResponse verifyPurchasePayment(UUID userId, UUID paymentId, VerifyPaymentRequest request) {
        return repository.verifyPurchasePayment(userId, paymentId, request);
    }

    @Override
    public Map<String, Object> handleRazorpayWebhook(String rawBody, String signature) {
        return repository.handleRazorpayWebhook(rawBody, signature);
    }

    @Override
    public RefundResponse createRefund(UUID actorId, UUID paymentId, CreateRefundRequest request) {
        return repository.createRefund(actorId, paymentId, request);
    }

    @Override
    public RefundResponse updateRefundStatus(UUID actorId, UUID refundId, UpdateRefundStatusRequest request) {
        return repository.updateRefundStatus(actorId, refundId, request);
    }

    @Override
    public RefundResponse createRefundInternal(InternalRefundRequest request) {
        return repository.createRefundInternal(request);
    }

    @Override
    public List<RefundResponse> listRefundsOwn(UUID userId, UUID paymentId) {
        return repository.listRefundsOwn(userId, paymentId);
    }

    @Override
    public PageResponse<RefundResponse> listAdminRefunds(String status, UUID paymentId, int page, int size) {
        return repository.listAdminRefunds(status, paymentId, page, size);
    }

    @Override
    public List<PaymentAuditResponse> listAudit(UUID paymentId, int page, int size) {
        return repository.listAudit(paymentId, page, size);
    }

    @Override
    public Map<String, Object> reconciliation(String from, String to) {
        return repository.reconciliation(from, to);
    }

    @Override
    public PageResponse<PurchasePaymentResponse> listPurchaseOwn(UUID userId, String status, int page, int size) {
        return repository.listPurchaseOwn(userId, status, page, size);
    }

    @Override
    public PurchasePaymentResponse getPurchaseOwn(UUID userId, UUID id) {
        return repository.getPurchaseOwn(userId, id);
    }

    @Override
    public PageResponse<SellingPaymentResponse> listSellingOwn(UUID customerId, UUID requestId, String status,
                                                               int page, int size) {
        return repository.listSellingOwn(customerId, requestId, status, page, size);
    }

    @Override
    public SellingPaymentResponse recordSellingPaymentInternal(SellingPaymentRecordRequest request) {
        return repository.recordSellingPaymentInternal(request);
    }

    @Override
    public List<SellingPaymentResponse> listSellingForRequestInternal(UUID requestId) {
        return repository.listSellingForRequestInternal(requestId);
    }

    @Override
    public PageResponse<AdminPaymentRow> listAdminPayments(String type, String status, String query, int page, int size) {
        return repository.listAdminPayments(type, status, query, page, size);
    }

    @Override
    public Map<String, Object> stats() {
        return repository.stats();
    }

    @Override
    public Map<String, Object> getPaymentStatusByOrder(UUID orderId) {
        return repository.getPaymentStatusByOrder(orderId);
    }
}
