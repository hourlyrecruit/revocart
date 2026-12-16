package com.revocart.operations.controller;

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

@RestController
@RequestMapping("/api/v1/admin/selling-requests")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSellingRequestController {

    private final SellingRequestService sellingRequestService;
    private final AcquisitionReportService reportService;

    public AdminSellingRequestController(SellingRequestService sellingRequestService,
                                         AcquisitionReportService reportService) {
        this.sellingRequestService = sellingRequestService;
        this.reportService = reportService;
    }

    @GetMapping
    public ResponseEntity<SellingRequestService.PageResponse<SellingRequestService.AdminSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visitType,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(sellingRequestService.listAdmin(status, visitType, query, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SellingRequestService.AdminDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.getAdmin(id));
    }

    @PostMapping("/{id}/status")
    public ResponseEntity<SellingRequestService.AdminDetail> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.StatusUpdateRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateStatusAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<SellingRequestService.AdminDetail> updateNotes(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.NotesRequest request) {
        return ResponseEntity.ok(sellingRequestService.updateNotesAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SellingRequestService.AdminDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.MessageRequest request) {
        return ResponseEntity.ok(sellingRequestService.addMessageAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/schedule")
    public ResponseEntity<SellingRequestService.AdminDetail> schedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.ScheduleRequest request) {
        return ResponseEntity.ok(sellingRequestService.scheduleAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/inspection/start")
    public ResponseEntity<SellingRequestService.AdminDetail> startInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) SellingRequestService.StartInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.startInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/inspection/complete")
    public ResponseEntity<SellingRequestService.AdminDetail> completeInspection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.CompleteInspectionRequest request) {
        return ResponseEntity.ok(sellingRequestService.completeInspectionAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/offer")
    public ResponseEntity<SellingRequestService.AdminDetail> makeOffer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.OfferRequest request) {
        return ResponseEntity.ok(sellingRequestService.makeOfferAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/collect")
    public ResponseEntity<SellingRequestService.AdminDetail> collect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) SellingRequestService.CollectRequest request) {
        return ResponseEntity.ok(sellingRequestService.collectDeviceAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/payment/initiate")
    public ResponseEntity<SellingRequestService.AdminDetail> initiatePayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.initiatePaymentAdmin(
                UUID.fromString(jwt.getSubject()), id));
    }

    @PostMapping("/{id}/payment/record")
    public ResponseEntity<SellingRequestService.AdminDetail> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SellingRequestService.RecordPaymentRequest request) {
        return ResponseEntity.ok(sellingRequestService.recordPaymentAdmin(
                UUID.fromString(jwt.getSubject()), id, request));
    }

    @PostMapping("/{id}/inventory-intake")
    public ResponseEntity<SellingRequestService.AdminDetail> createInventoryIntake(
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

    @GetMapping("/{id}/corrections")
    public ResponseEntity<java.util.List<java.util.Map<String, Object>>> listCorrections(@PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.listCorrectionsAdmin(id));
    }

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

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SellingRequestService.AttachmentResponse> uploadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attachmentType) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.uploadAttachment(
                UUID.fromString(jwt.getSubject()), "ADMIN", id, file, attachmentType));
    }

    @GetMapping("/{id}/attachments/{attachmentId}/download")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        SellingRequestService.AttachmentDownload download = sellingRequestService.downloadAttachment(
                UUID.fromString(jwt.getSubject()), true, id, attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" +
                        download.originalFilename().replace("\"", "") + "\"")
                .body(download.resource());
    }
}
