package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.CancelRequest;
import com.revocart.operations.dto.request.CreateSellingRequest;
import com.revocart.operations.dto.response.AttachmentDownload;
import com.revocart.operations.dto.response.AttachmentResponse;
import com.revocart.operations.dto.response.CustomerDetail;
import com.revocart.operations.dto.response.CustomerSummary;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.service.SellingRequestService;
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
import java.util.UUID;

@Tag(name = "11 - Selling Request", description = "Manages Selling Request operations for this service.")
@RestController
@RequestMapping("/api/v1/selling-requests")
public class SellingRequestController {

    private final SellingRequestService sellingRequestService;

    public SellingRequestController(SellingRequestService sellingRequestService) {
        this.sellingRequestService = sellingRequestService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create")
    @PostMapping
    public ResponseEntity<CustomerDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CreateSellingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sellingRequestService.create(UUID.fromString(jwt.getSubject()), request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<PageResponse<CustomerSummary>> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(sellingRequestService.listOwn(UUID.fromString(jwt.getSubject()),
                status, query, page, size));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<CustomerDetail> get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<CustomerDetail> cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) CancelRequest request) {
        return ResponseEntity.ok(sellingRequestService.cancelOwn(UUID.fromString(jwt.getSubject()), id, request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Upload attachment")
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attachmentType) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.uploadAttachment(
                UUID.fromString(jwt.getSubject()), "BUYER", id, file, attachmentType));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Download attachment")
    @GetMapping("/{id}/attachments/{attachmentId}/download")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        AttachmentDownload download = sellingRequestService.downloadAttachment(
                UUID.fromString(jwt.getSubject()), false, id, attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" +
                        download.originalFilename().replace("\"", "") + "\"")
                .body(download.resource());
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Delete attachment")
    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        sellingRequestService.deleteAttachment(UUID.fromString(jwt.getSubject()), "BUYER", id, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
