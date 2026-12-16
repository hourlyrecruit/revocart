package com.revocart.orderfulfillment.service.impl;

import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.dto.response.InvoiceResponse;
import com.revocart.orderfulfillment.repository.InvoiceRepository;
import com.revocart.orderfulfillment.service.InvoiceService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class InvoiceServiceImpl implements InvoiceService {

    private final InvoiceRepository repository;

    public InvoiceServiceImpl(InvoiceRepository repository) {
        this.repository = repository;
    }

    @Override
    public InvoiceResponse issueInvoice(UUID actorId, UUID orderId) {
        return repository.issueInvoice(actorId, orderId);
    }

    @Override
    public InvoiceResponse getBuyerInvoice(UUID userId, UUID orderId) {
        return repository.getBuyerInvoice(userId, orderId);
    }

    @Override
    public InvoiceResponse getInvoice(UUID invoiceId) {
        return repository.getInvoice(invoiceId);
    }

    @Override
    public InvoiceResponse getInvoiceByOrder(UUID orderId) {
        return repository.getInvoiceByOrder(orderId);
    }

    @Override
    public Map<String, Object> listInvoices(String status, int page, int size) {
        return repository.listInvoices(status, page, size);
    }

    @Override
    public InvoiceResponse cancelInvoice(UUID actorId, UUID invoiceId, String reason) {
        return repository.cancelInvoice(actorId, invoiceId, reason);
    }

    @Override
    public Map<String, Object> issueCreditNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        return repository.issueCreditNote(actorId, invoiceId, request);
    }

    @Override
    public Map<String, Object> issueDebitNote(UUID actorId, UUID invoiceId, NoteRequest request) {
        return repository.issueDebitNote(actorId, invoiceId, request);
    }

    @Override
    public Map<String, Object> gstReport(String from, String to) {
        return repository.gstReport(from, to);
    }
}
