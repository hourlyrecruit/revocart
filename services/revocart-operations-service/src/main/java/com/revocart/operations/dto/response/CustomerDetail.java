package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.CustomerDetail;
import com.revocart.operations.dto.response.CustomerTimelineEntry;
import com.revocart.operations.dto.response.MessageResponse;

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

public record CustomerDetail(
            UUID id, String requestReference, UUID customerId, String status,
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiMasked, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes, String visitType, UUID preferredStoreId,
            Instant preferredStart, Instant preferredEnd, String addressLine1, String addressLine2,
            String city, String state, String pincode, String customerName, String customerPhone,
            String customerEmail, String customerVisibleMessage, BigDecimal offerAmount,
            String offerCurrency, String offerNotes, Instant offerMadeAt, String customerDecision,
            Instant customerDecisionAt, String customerDecisionNote, Instant inspectionCompletedAt,
            Instant collectedAt, String collectionReceipt, String rejectionReason,
            String cancellationReason, Instant createdAt, Instant updatedAt,
            boolean canAcceptOffer, boolean canDeclineOffer, boolean canCancel,
            List<CustomerTimelineEntry> timeline, List<MessageResponse> messages,
            List<AttachmentResponse> attachments, AppointmentResponse appointment
    ) {
    }
