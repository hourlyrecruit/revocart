package com.revocart.operations.service;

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

public interface SellingRequestService {

    public CustomerDetail create(UUID customerId, CreateSellingRequest request);

    public PageResponse<CustomerSummary> listOwn(UUID customerId, String status, String query, int page, int size);

    public CustomerDetail getOwn(UUID customerId, UUID id);

    public CustomerDetail cancelOwn(UUID customerId, UUID id, CancelRequest request);

    public AttachmentResponse uploadAttachment(UUID userId, String role, UUID id, MultipartFile file, String attachmentType);

    public AttachmentDownload downloadAttachment(UUID userId, boolean admin, UUID id, UUID attachmentId);

    public PageResponse<AdminSummary> listAdmin(String status, String visitType, String query,
                                                    LocalDate from, LocalDate to, int page, int size);

    public AdminDetail getAdmin(UUID id);

    public AdminDetail updateStatusAdmin(UUID actorId, UUID id, StatusUpdateRequest request);

    public AdminDetail createInventoryIntakeAdmin(UUID actorId, UUID id);

    public Map<String, Object> recordCorrectionAdmin(UUID actorId, UUID id, Map<String, Object> body);

    public List<Map<String, Object>> listCorrectionsAdmin(UUID id);

    public List<Map<String, Object>> reportRows(LocalDate from, LocalDate to, String status);

    public AdminDetail updateNotesAdmin(UUID actorId, UUID id, NotesRequest request);

    public AdminDetail addMessageAdmin(UUID actorId, UUID id, MessageRequest request);

    public AdminDetail scheduleAdmin(UUID actorId, UUID id, ScheduleRequest request);

    public AdminDetail startInspectionAdmin(UUID actorId, UUID id, StartInspectionRequest request);

    public AdminDetail completeInspectionAdmin(UUID actorId, UUID id, CompleteInspectionRequest request);

    public AdminDetail collectDeviceAdmin(UUID actorId, UUID id, CollectRequest request);

    public AdminDetail initiatePaymentAdmin(UUID actorId, UUID id);

    public AdminDetail recordPaymentAdmin(UUID actorId, UUID id, RecordPaymentRequest request);

    public void appointmentRescheduledInternal(UUID id, Map<String, Object> payload);

    public void appointmentStatusInternal(UUID id, Map<String, Object> payload);

    public AdminDetail getInternal(UUID id);

    public Map<String, Object> stats();

}
