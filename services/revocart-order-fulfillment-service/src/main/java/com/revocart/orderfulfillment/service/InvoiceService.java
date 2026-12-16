package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.dto.response.InvoiceResponse;

import java.util.Map;
import java.util.UUID;

public interface InvoiceService {

    InvoiceResponse issueInvoice(UUID actorId, UUID orderId);

    InvoiceResponse getBuyerInvoice(UUID userId, UUID orderId);

    InvoiceResponse getInvoice(UUID invoiceId);

    InvoiceResponse getInvoiceByOrder(UUID orderId);

    Map<String, Object> listInvoices(String status, int page, int size);

    InvoiceResponse cancelInvoice(UUID actorId, UUID invoiceId, String reason);

    Map<String, Object> issueCreditNote(UUID actorId, UUID invoiceId, NoteRequest request);

    Map<String, Object> issueDebitNote(UUID actorId, UUID invoiceId, NoteRequest request);

    Map<String, Object> gstReport(String from, String to);
}
