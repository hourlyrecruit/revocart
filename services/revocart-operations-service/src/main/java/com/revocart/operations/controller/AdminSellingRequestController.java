package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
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
import com.revocart.operations.service.AcquisitionReportService;
import com.revocart.operations.service.SellingRequestService;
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

    @Operation(summary = "List")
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

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<AdminDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.getAdmin(id));
    }

    @Operation(summary = "Update status")
    @PostMapping("/{id}/status")
    public ResponseEntity<AdminDetail> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody StatusUpdateRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateStatusAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Update notes")
    @PostMapping("/{id}/notes")
    public ResponseEntity<AdminDetail> updateNotes(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody NotesRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateNotesAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Add message")
    @PostMapping("/{id}/messages")
    public ResponseEntity<AdminDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody MessageRequest request) {
        return ResponseEntity.ok(sellingRequestService.addMessageAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Schedule")
    @PostMapping("/{id}/schedule")
    public ResponseEntity<AdminDetail> schedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody ScheduleRequest request) {
        return ResponseEntity.ok(sellingRequestService.scheduleAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Start inspection")
    @PostMapping("/{id}/inspection/start")
    public ResponseEntity<AdminDetail> startInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) StartInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.startInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Complete inspection")
    @PostMapping("/{id}/inspection/complete")
    public ResponseEntity<AdminDetail> completeInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody CompleteInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.completeInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Collect")
    @PostMapping("/{id}/collect")
    public ResponseEntity<AdminDetail> collect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) CollectRequest request) {
        return ResponseEntity.ok(sellingRequestService.collectDeviceAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Initiate payment")
    @PostMapping("/{id}/payment/initiate")
    public ResponseEntity<AdminDetail> initiatePayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.initiatePaymentAdmin(
                UUID.fromString(jwt.getSubject()), id));
    }

    @Operation(summary = "Record payment")
    @PostMapping("/{id}/payment/record")
    public ResponseEntity<AdminDetail> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody RecordPaymentRequest request) {
        return ResponseEntity.ok(sellingRequestService.recordPaymentAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @Operation(summary = "Create inventory intake")
    @PostMapping("/{id}/inventory-intake")
    public ResponseEntity<AdminDetail> createInventoryIntake(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.createInventoryIntakeAdmin(
                UUID.fromString(jwt.getSubject()), id));
    }

    @PostMapping("/{id}/corrections")
    public ResponseEntity<java.util.Map<String, Object>> recordCorrection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody java.util.Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.recordCorrectionAdmin(
                UUID.fromString(jwt.getSubject()), id, body));
    }

    @Operation(summary = "Acquisition report")
    @GetMapping("/{id}/corrections")
    public ResponseEntity<java.util.List<java.util.Map<String, Object>>> listCorrections(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.listCorrectionsAdmin(id));
    }

    @Operation(summary = "Acquisition report")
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

    @Operation(summary = "Upload attachment")
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attachmentType) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.uploadAttachment(
                UUID.fromString(jwt.getSubject()), "ADMIN", id, file, attachmentType));
    }

    @Operation(summary = "Download attachment")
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

    @Operation(summary = "Delete attachment")
    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        sellingRequestService.deleteAttachment(UUID.fromString(jwt.getSubject()), "ADMIN", id, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
