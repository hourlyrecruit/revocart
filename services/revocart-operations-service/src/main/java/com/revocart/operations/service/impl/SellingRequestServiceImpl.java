package com.revocart.operations.service.impl;

import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.dto.request.CancelRequest;
import com.revocart.operations.dto.request.CollectRequest;
import com.revocart.operations.dto.request.CompleteInspectionRequest;
import com.revocart.operations.dto.request.CreateSellingRequest;
import com.revocart.operations.dto.request.DecisionRequest;
import com.revocart.operations.dto.request.MessageRequest;
import com.revocart.operations.dto.request.NotesRequest;
import com.revocart.operations.dto.request.OfferRequest;
import com.revocart.operations.dto.request.RecordPaymentRequest;
import com.revocart.operations.dto.request.ScheduleRequest;
import com.revocart.operations.dto.request.StartInspectionRequest;
import com.revocart.operations.dto.request.StatusUpdateRequest;
import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AdminDetail;
import com.revocart.operations.dto.response.AdminSummary;
import com.revocart.operations.dto.response.AdminTimelineEntry;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AttachmentDownload;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.AuditEntry;
import com.revocart.operations.dto.response.CustomerDetail;
import com.revocart.operations.dto.response.CustomerSummary;
import com.revocart.operations.dto.response.CustomerTimelineEntry;
import com.revocart.operations.dto.response.MessageResponse;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.dto.response.StoredFile;
import com.revocart.operations.service.AcquisitionStatus;
import com.revocart.operations.client.InventoryInternalClient;
import com.revocart.operations.client.NotificationInternalClient;
import com.revocart.operations.client.PaymentInternalClient;
import com.revocart.operations.exception.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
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

import com.revocart.operations.repository.SellingRequestRepository;
import com.revocart.operations.service.SellingRequestService;
import org.springframework.stereotype.Service;

@Service
public class SellingRequestServiceImpl implements SellingRequestService {

    private final SellingRequestRepository repository;

    public SellingRequestServiceImpl(SellingRequestRepository repository) {
        this.repository = repository;
    }

    @Override
    public CustomerDetail create(UUID customerId, CreateSellingRequest request) {
            return repository.create(customerId, request);
        }

    @Override
    public PageResponse<CustomerSummary> listOwn(UUID customerId, String status, String query, int page, int size) {
            return repository.listOwn(customerId, status, query, page, size);
        }

    @Override
    public CustomerDetail getOwn(UUID customerId, UUID id) {
            return repository.getOwn(customerId, id);
        }


    @Override
    public CustomerDetail cancelOwn(UUID customerId, UUID id, CancelRequest request) {
            return repository.cancelOwn(customerId, id, request);
        }

    @Override
    public AttachmentResponse uploadAttachment(UUID userId, String role, UUID id, MultipartFile file, String attachmentType) {
            return repository.uploadAttachment(userId, role, id, file, attachmentType);
        }

    @Override
    public AttachmentDownload downloadAttachment(UUID userId, boolean admin, UUID id, UUID attachmentId) {
            return repository.downloadAttachment(userId, admin, id, attachmentId);
        }

    @Override
    public PageResponse<AdminSummary> listAdmin(String status, String visitType, String query,
                                                    LocalDate from, LocalDate to, int page, int size) {
            return repository.listAdmin(status, visitType, query, from, to, page, size);
        }

    @Override
    public AdminDetail getAdmin(UUID id) {
            return repository.getAdmin(id);
        }

    @Override
    public AdminDetail updateStatusAdmin(UUID actorId, UUID id, StatusUpdateRequest request) {
            return repository.updateStatusAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail createInventoryIntakeAdmin(UUID actorId, UUID id) {
            return repository.createInventoryIntakeAdmin(actorId, id);
        }

    @Override
    public Map<String, Object> recordCorrectionAdmin(UUID actorId, UUID id, Map<String, Object> body) {
            return repository.recordCorrectionAdmin(actorId, id, body);
        }

    @Override
    public List<Map<String, Object>> listCorrectionsAdmin(UUID id) {
            return repository.listCorrectionsAdmin(id);
        }

    @Override
    public List<Map<String, Object>> reportRows(LocalDate from, LocalDate to, String status) {
            return repository.reportRows(from, to, status);
        }

    @Override
    public AdminDetail updateNotesAdmin(UUID actorId, UUID id, NotesRequest request) {
            return repository.updateNotesAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail addMessageAdmin(UUID actorId, UUID id, MessageRequest request) {
            return repository.addMessageAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail scheduleAdmin(UUID actorId, UUID id, ScheduleRequest request) {
            return repository.scheduleAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail startInspectionAdmin(UUID actorId, UUID id, StartInspectionRequest request) {
            return repository.startInspectionAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail completeInspectionAdmin(UUID actorId, UUID id, CompleteInspectionRequest request) {
            return repository.completeInspectionAdmin(actorId, id, request);
        }

    

    @Override
    public AdminDetail collectDeviceAdmin(UUID actorId, UUID id, CollectRequest request) {
            return repository.collectDeviceAdmin(actorId, id, request);
        }

    @Override
    public AdminDetail initiatePaymentAdmin(UUID actorId, UUID id) {
            return repository.initiatePaymentAdmin(actorId, id);
        }

    @Override
    public AdminDetail recordPaymentAdmin(UUID actorId, UUID id, RecordPaymentRequest request) {
            return repository.recordPaymentAdmin(actorId, id, request);
        }

    @Override
    public void appointmentRescheduledInternal(UUID id, Map<String, Object> payload) {
            repository.appointmentRescheduledInternal(id, payload);
        }

    @Override
    public void appointmentStatusInternal(UUID id, Map<String, Object> payload) {
            repository.appointmentStatusInternal(id, payload);
        }

    @Override
    public AdminDetail getInternal(UUID id) {
            return repository.getInternal(id);
        }

    @Override
    public Map<String, Object> stats() {
            return repository.stats();
        }

}
