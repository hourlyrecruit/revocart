package com.revocart.supportnotification.service.impl;

import com.revocart.supportnotification.dto.request.AddMessageRequest;
import com.revocart.supportnotification.dto.request.CreateTicketRequest;
import com.revocart.supportnotification.dto.request.UpdateStatusRequest;
import com.revocart.supportnotification.dto.response.MessageResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.TicketDetail;
import com.revocart.supportnotification.dto.response.TicketSummary;
import com.revocart.supportnotification.repository.SupportRepository;
import com.revocart.supportnotification.service.SupportService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class SupportServiceImpl implements SupportService {

    private final SupportRepository repository;

    public SupportServiceImpl(SupportRepository repository) {
        this.repository = repository;
    }

    @Override
    public TicketDetail createTicket(UUID userId, CreateTicketRequest request) {
        return repository.createTicket(userId, request);
    }

    @Override
    public PageResponse<TicketSummary> listOwn(UUID userId, String status, int page, int size) {
        return repository.listOwn(userId, status, page, size);
    }

    @Override
    public TicketDetail getOwn(UUID userId, UUID id) {
        return repository.getOwn(userId, id);
    }

    @Override
    public TicketDetail addOwnMessage(UUID userId, UUID id, String message) {
        return repository.addOwnMessage(userId, id, message);
    }

    @Override
    public PageResponse<TicketSummary> listAdmin(String status, String query, int page, int size) {
        return repository.listAdmin(status, query, page, size);
    }

    @Override
    public TicketDetail getAdmin(UUID id) {
        return repository.getAdmin(id);
    }

    @Override
    public TicketDetail updateStatusAdmin(UUID actorId, UUID id, String targetStatus, String note) {
        return repository.updateStatusAdmin(actorId, id, targetStatus, note);
    }

    @Override
    public TicketDetail addAdminMessage(UUID actorId, UUID id, String message, boolean internal) {
        return repository.addAdminMessage(actorId, id, message, internal);
    }

    @Override
    public Map<String, Object> stats() {
        return repository.stats();
    }
}
