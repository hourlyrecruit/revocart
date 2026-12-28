package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.CollectRequest;
import com.revocart.operations.dto.request.CompleteInspectionRequest;
import com.revocart.operations.dto.request.MessageRequest;
import com.revocart.operations.dto.request.NotesRequest;
import com.revocart.operations.dto.request.RecordPaymentRequest;
import com.revocart.operations.dto.request.ScheduleRequest;
import com.revocart.operations.dto.request.StartInspectionRequest;
import com.revocart.operations.dto.request.StatusUpdateRequest;
import com.revocart.operations.dto.response.AdminDetail;
import com.revocart.operations.dto.response.AdminSummary;
import com.revocart.operations.dto.response.AttachmentDownload;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.AcquisitionReportService;
import com.revocart.operations.service.SellingRequestService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ContentDisposition;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "03 - Admin Selling Request", description = "Manages Admin Selling Request operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/selling-requests")
@PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
public class AdminSellingRequestController {

    private final SellingRequestService sellingRequestService;
    private final AcquisitionReportService reportService;

    public AdminSellingRequestController(SellingRequestService sellingRequestService,
                                         AcquisitionReportService reportService) {
        this.sellingRequestService = sellingRequestService;
        this.reportService = reportService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling requests returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List", description = "PURPOSE: Lists selling requests for staff. WHAT: Filters by status, visit type, query, and dates. WHEN: When staff reviews requests. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping
    public ResponseEntity<PageResponse<AdminSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visitType,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(sellingRequestService.listAdmin(status, visitType, query, from, to, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling request returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get", description = "PURPOSE: Gets one selling request. WHAT: Loads full admin details. WHEN: When staff opens a request. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/{id}")
    public ResponseEntity<AdminDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.getAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update status", description = "PURPOSE: Updates selling request status. WHAT: Validates and applies the status change. WHEN: When the request moves to a new stage. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/status")
    public ResponseEntity<AdminDetail> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody StatusUpdateRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateStatusAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notes updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update notes", description = "PURPOSE: Updates internal notes. WHAT: Saves notes on the request. WHEN: When staff adds notes. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/notes")
    public ResponseEntity<AdminDetail> updateNotes(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody NotesRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateNotesAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message added.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Add message", description = "PURPOSE: Adds a message to the request. WHAT: Stores the staff message. WHEN: When staff contacts the buyer. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/messages")
    public ResponseEntity<AdminDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody MessageRequest request) {
        return ResponseEntity.ok(sellingRequestService.addMessageAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Schedule updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Schedule", description = "PURPOSE: Schedules a visit or inspection. WHAT: Stores the schedule details. WHEN: When staff arranges a visit. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/schedule")
    public ResponseEntity<AdminDetail> schedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody ScheduleRequest request) {
        return ResponseEntity.ok(sellingRequestService.scheduleAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inspection started.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Start inspection", description = "PURPOSE: Starts an inspection. WHAT: Updates the request to the inspection stage. WHEN: When staff starts inspecting the device. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/inspection/start")
    public ResponseEntity<AdminDetail> startInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) StartInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.startInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inspection completed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Complete inspection", description = "PURPOSE: Completes an inspection. WHAT: Records the inspection outcome. WHEN: When inspection is finished. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/inspection/complete")
    public ResponseEntity<AdminDetail> completeInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody CompleteInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.completeInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device collected.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Collect", description = "PURPOSE: Collects a device from the buyer. WHAT: Records collection details. WHEN: When staff takes the device. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/collect")
    public ResponseEntity<AdminDetail> collect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) CollectRequest request) {
        return ResponseEntity.ok(sellingRequestService.collectDeviceAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment initiated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Payment already initiated or request not ready.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Initiate payment", description = "PURPOSE: Initiates payout for a request. WHAT: Starts the payout flow. WHEN: When the payout is ready. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/payment/initiate")
    public ResponseEntity<AdminDetail> initiatePayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.initiatePaymentAdmin(
                UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Record payment", description = "PURPOSE: Records a payout result. WHAT: Stores payment details for the request. WHEN: When payout is confirmed. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/payment/record")
    public ResponseEntity<AdminDetail> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody RecordPaymentRequest request) {
        return ResponseEntity.ok(sellingRequestService.recordPaymentAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Inventory intake created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AdminDetail.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Inventory intake already exists.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create inventory intake", description = "PURPOSE: Creates inventory intake for a request. WHAT: Starts inventory intake processing. WHEN: When the acquired device enters inventory. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/inventory-intake")
    public ResponseEntity<AdminDetail> createInventoryIntake(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.createInventoryIntakeAdmin(
                UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Correction recorded.", content = @Content(mediaType = "application/json")),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Record correction", description = "PURPOSE: Records a request correction. WHAT: Stores the correction entry. WHEN: When staff fixes request data. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/{id}/corrections")
    public ResponseEntity<java.util.Map<String, Object>> recordCorrection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody java.util.Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.recordCorrectionAdmin(
                UUID.fromString(jwt.getSubject()), id, body));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Corrections returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(type = "object")))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List corrections", description = "PURPOSE: Lists request corrections. WHAT: Returns the correction history. WHEN: When reviewing request changes. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/{id}/corrections")
    public ResponseEntity<java.util.List<java.util.Map<String, Object>>> listCorrections(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.listCorrectionsAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Report generated."),
            @ApiResponse(responseCode = "400", description = "INVALID_EXPORT_FORMAT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "EXPORT_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Acquisition report", description = "PURPOSE: Exports the acquisition report. WHAT: Generates a PDF or XLSX file. WHEN: When staff needs acquisition data. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/reports/acquisition")
    public ResponseEntity<byte[]> acquisitionReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "pdf") String format) {
        java.util.List<java.util.Map<String, Object>> rows = sellingRequestService.reportRows(from, to, status);
        String normalized = format == null ? "pdf" : format.trim().toLowerCase(java.util.Locale.ROOT);
        if ("xlsx".equals(normalized)) {
            byte[] body = reportService.exportXlsx("Acquisition Report", rows);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("acquisition-report.xlsx").build().toString())
                    .body(body);
        }
        if (!"pdf".equals(normalized)) {
            throw new com.revocart.operations.exception.ApiException(HttpStatus.BAD_REQUEST, "INVALID_EXPORT_FORMAT",
                    "Report format must be pdf or xlsx.");
        }
        byte[] body = reportService.exportPdf("Acquisition Report", rows);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("acquisition-report.pdf").build().toString())
                .body(body);
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Attachment uploaded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AttachmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "FILE_REQUIRED or UNSUPPORTED_FILE_TYPE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "FILE_TOO_LARGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Upload attachment", description = "PURPOSE: Uploads an admin attachment. WHAT: Validates and stores the file. WHEN: When staff adds documents or photos. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attachmentType) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.uploadAttachment(
                UUID.fromString(jwt.getSubject()), "ADMIN", id, file, attachmentType));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Attachment downloaded."),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND, ATTACHMENT_NOT_FOUND or FILE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Download attachment", description = "PURPOSE: Downloads an admin attachment. WHAT: Returns the stored file. WHEN: When staff opens an attachment. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/{id}/attachments/{attachmentId}/download")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        AttachmentDownload download = sellingRequestService.downloadAttachment(
                UUID.fromString(jwt.getSubject()), true, id, attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" +
                        download.originalFilename().replace("\"", "") + "\"")
                .body(download.resource());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Attachment deleted."),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND or ATTACHMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Delete attachment", description = "PURPOSE: Deletes an admin attachment. WHAT: Removes the stored file. WHEN: When staff deletes an attachment. AUTHORIZATION: Bearer token with an operations authority.")
    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        sellingRequestService.deleteAttachment(UUID.fromString(jwt.getSubject()), "ADMIN", id, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
