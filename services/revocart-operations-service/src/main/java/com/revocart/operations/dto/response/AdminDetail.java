package com.revocart.operations.dto.response;

import com.revocart.operations.dto.response.AdminTimelineEntry;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.AuditEntry;
import com.revocart.operations.dto.response.MessageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AdminDetail(
            UUID id, String requestReference, UUID customerId, String status,
            String deviceCategory, String brand, String model, String variant, String storage,
            Integer purchaseYear, String imeiSerial, Map<String, Object> conditionChecklist,
            List<String> accessories, String customerNotes, String visitType, UUID preferredStoreId,
            Instant preferredStart, Instant preferredEnd, String addressLine1, String addressLine2,
            String city, String state, String pincode, String customerName, String customerPhone,
            String customerEmail, String customerVisibleMessage, String internalNotes,
            BigDecimal offerAmount, String offerCurrency, String offerNotes, Instant offerMadeAt,
            UUID offerMadeBy, String customerDecision, Instant customerDecisionAt,
            String customerDecisionNote, int offerVersion, Instant inspectionStartedAt,
            Instant inspectionCompletedAt, UUID inspectedBy, String inspectionResult,
            String inspectionFindings, Map<String, Object> inspectionTests,
            List<String> inspectionPhotos, UUID collectedBy, Instant collectedAt,
            String collectionReceipt, String rejectionReason, String cancellationReason,
            Instant createdAt, Instant updatedAt, List<String> allowedTransitions,
            List<String> genericTransitions, List<AdminTimelineEntry> timeline,
            List<MessageResponse> messages, List<AttachmentResponse> attachments,
            List<AuditEntry> audit, AppointmentResponse appointment
    ) {
    }
