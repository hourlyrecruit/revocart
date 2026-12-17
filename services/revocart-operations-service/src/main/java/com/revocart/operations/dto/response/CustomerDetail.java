package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.CustomerTimelineEntry;
import com.revocart.operations.dto.response.MessageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
