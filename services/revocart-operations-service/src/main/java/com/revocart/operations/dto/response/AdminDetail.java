package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Selling request details for staff.")
public record AdminDetail(
        @Schema(description = "Selling request ID.") UUID id,
        @Schema(description = "Selling request reference.") String requestReference,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Request status.") String status,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "Storage capacity.") String storage,
        @Schema(description = "Purchase year.") Integer purchaseYear,
        @Schema(description = "IMEI or serial number.") String imeiSerial,
        @Schema(description = "Condition checklist values.") Map<String, Object> conditionChecklist,
        @Schema(description = "Included accessories.") List<String> accessories,
        @Schema(description = "Customer notes.") String customerNotes,
        @Schema(description = "Visit type.") String visitType,
        @Schema(description = "Preferred store ID.") UUID preferredStoreId,
        @Schema(description = "Preferred start time.") Instant preferredStart,
        @Schema(description = "Preferred end time.") Instant preferredEnd,
        @Schema(description = "Address line 1.") String addressLine1,
        @Schema(description = "Address line 2.") String addressLine2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Customer email address.") String customerEmail,
        @Schema(description = "Latest message shown to the customer.") String customerVisibleMessage,
        @Schema(description = "Internal notes.") String internalNotes,
        @Schema(description = "Offer amount.") BigDecimal offerAmount,
        @Schema(description = "Offer currency.") String offerCurrency,
        @Schema(description = "Offer notes.") String offerNotes,
        @Schema(description = "Offer time.") Instant offerMadeAt,
        @Schema(description = "User ID that made the offer.") UUID offerMadeBy,
        @Schema(description = "Customer decision.") String customerDecision,
        @Schema(description = "Customer decision time.") Instant customerDecisionAt,
        @Schema(description = "Customer decision note.") String customerDecisionNote,
        @Schema(description = "Offer version.") int offerVersion,
        @Schema(description = "Inspection start time.") Instant inspectionStartedAt,
        @Schema(description = "Inspection completion time.") Instant inspectionCompletedAt,
        @Schema(description = "User ID that inspected the device.") UUID inspectedBy,
        @Schema(description = "Inspection result.") String inspectionResult,
        @Schema(description = "Inspection findings.") String inspectionFindings,
        @Schema(description = "Inspection test values.") Map<String, Object> inspectionTests,
        @Schema(description = "Inspection photo URLs or references.") List<String> inspectionPhotos,
        @Schema(description = "User ID that collected the device.") UUID collectedBy,
        @Schema(description = "Collection time.") Instant collectedAt,
        @Schema(description = "Collection receipt reference.") String collectionReceipt,
        @Schema(description = "Rejection reason, if rejected.") String rejectionReason,
        @Schema(description = "Cancellation reason, if cancelled.") String cancellationReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Allowed status transitions.") List<String> allowedTransitions,
        @Schema(description = "Allowed generic status transitions.") List<String> genericTransitions,
        @Schema(description = "Request timeline.") List<AdminTimelineEntry> timeline,
        @Schema(description = "Request messages.") List<MessageResponse> messages,
        @Schema(description = "Request attachments.") List<AttachmentResponse> attachments,
        @Schema(description = "Audit entries.") List<AuditEntry> audit,
        @Schema(description = "Linked appointment.") AppointmentResponse appointment
) {
}
