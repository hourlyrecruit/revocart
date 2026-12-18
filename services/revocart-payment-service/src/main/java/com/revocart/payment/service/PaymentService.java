package com.revocart.payment.service;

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

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface PaymentService {

    PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request);

    PurchasePaymentResponse createPurchasePayment(UUID userId, CreatePaymentRequest request, String idempotencyKey);

    PurchasePaymentResponse verifyPurchasePayment(UUID userId, UUID paymentId, VerifyPaymentRequest request);

    Map<String, Object> handleRazorpayWebhook(String rawBody, String signature);

    RefundResponse createRefund(UUID actorId, UUID paymentId, CreateRefundRequest request);

    RefundResponse updateRefundStatus(UUID actorId, UUID refundId, UpdateRefundStatusRequest request);

    RefundResponse createRefundInternal(InternalRefundRequest request);

    List<RefundResponse> listRefundsOwn(UUID userId, UUID paymentId);

    PageResponse<RefundResponse> listAdminRefunds(String status, UUID paymentId, int page, int size);

    List<PaymentAuditResponse> listAudit(UUID paymentId, int page, int size);

    Map<String, Object> reconciliation(String from, String to);

    PageResponse<PurchasePaymentResponse> listPurchaseOwn(UUID userId, String status, int page, int size);

    PurchasePaymentResponse getPurchaseOwn(UUID userId, UUID id);

    PageResponse<SellingPaymentResponse> listSellingOwn(UUID customerId, UUID requestId, String status,
                                                       int page, int size);

    SellingPaymentResponse recordSellingPaymentInternal(SellingPaymentRecordRequest request);

    List<SellingPaymentResponse> listSellingForRequestInternal(UUID requestId);

    PageResponse<AdminPaymentRow> listAdminPayments(String type, String status, String query, int page, int size);

    Map<String, Object> stats();

    Map<String, Object> getPaymentStatusByOrder(UUID orderId);
}
