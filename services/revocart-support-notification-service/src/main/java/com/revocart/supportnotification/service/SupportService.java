package com.revocart.supportnotification.service;

import com.revocart.supportnotification.dto.request.AddMessageRequest;
import com.revocart.supportnotification.dto.request.CreateTicketRequest;
import com.revocart.supportnotification.dto.request.UpdateStatusRequest;
import com.revocart.supportnotification.dto.response.MessageResponse;
import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.TicketDetail;
import com.revocart.supportnotification.dto.response.TicketSummary;

import java.util.Map;
import java.util.UUID;

public interface SupportService {

    TicketDetail createTicket(UUID userId, CreateTicketRequest request);

    PageResponse<TicketSummary> listOwn(UUID userId, String status, int page, int size);

    TicketDetail getOwn(UUID userId, UUID id);

    TicketDetail addOwnMessage(UUID userId, UUID id, String message);

    PageResponse<TicketSummary> listAdmin(String status, String query, int page, int size);

    TicketDetail getAdmin(UUID id);

    TicketDetail updateStatusAdmin(UUID actorId, UUID id, String targetStatus, String note);

    TicketDetail addAdminMessage(UUID actorId, UUID id, String message, boolean internal);

    Map<String, Object> stats();
}
