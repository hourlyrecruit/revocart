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
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.SellingRequestService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/selling-requests")
public class SellingRequestController {

    private final SellingRequestService sellingRequestService;

    public SellingRequestController(SellingRequestService sellingRequestService) {
        this.sellingRequestService = sellingRequestService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Selling request created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create selling request",
            description = """
                    PURPOSE:
                    Creates a request to sell a device.

                    WHAT THIS API DOES:
                    Validates the request and stores a new selling request.

                    WHEN TO USE:
                    Use when a buyer wants to sell a device.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping
    public ResponseEntity<CustomerDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CreateSellingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sellingRequestService.create(UUID.fromString(jwt.getSubject()), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling requests returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own selling requests",
            description = """
                    PURPOSE:
                    Returns a page of the caller's selling requests.

                    WHAT THIS API DOES:
                    Filters the caller's selling requests by status and query text.

                    WHEN TO USE:
                    Use when a buyer reviews selling requests.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling request returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own selling request",
            description = """
                    PURPOSE:
                    Returns one selling request owned by the caller.

                    WHAT THIS API DOES:
                    Checks ownership and loads the selling request.

                    WHEN TO USE:
                    Use when a buyer opens a selling request.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<CustomerDetail> get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(sellingRequestService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling request cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own selling request",
            description = """
                    PURPOSE:
                    Cancels a selling request owned by the caller.

                    WHAT THIS API DOES:
                    Validates the cancellation and updates the request.

                    WHEN TO USE:
                    Use when a buyer cancels a selling request.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/{id}/cancel")
    public ResponseEntity<CustomerDetail> cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) CancelRequest request) {
        return ResponseEntity.ok(sellingRequestService.cancelOwn(UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Attachment uploaded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AttachmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "FILE_REQUIRED or UNSUPPORTED_FILE_TYPE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ATTACHMENT_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "FILE_TOO_LARGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Upload attachment",
            description = """
                    PURPOSE:
                    Uploads a file for a selling request.

                    WHAT THIS API DOES:
                    Validates the file and stores it as an attachment.

                    WHEN TO USE:
                    Use when a buyer adds photos or documents.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attachmentType) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sellingRequestService.uploadAttachment(
                UUID.fromString(jwt.getSubject()), "BUYER", id, file, attachmentType));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Attachment downloaded."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND, ATTACHMENT_NOT_FOUND or FILE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Download attachment",
            description = """
                    PURPOSE:
                    Downloads a selling request attachment.

                    WHAT THIS API DOES:
                    Checks access and returns the stored file.

                    WHEN TO USE:
                    Use when a buyer opens an attachment.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Attachment deleted."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND or ATTACHMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "ATTACHMENT_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Delete attachment",
            description = """
                    PURPOSE:
                    Deletes a selling request attachment.

                    WHAT THIS API DOES:
                    Checks access and removes the attachment.

                    WHEN TO USE:
                    Use when a buyer removes an uploaded file.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID attachmentId) {
        sellingRequestService.deleteAttachment(UUID.fromString(jwt.getSubject()), "BUYER", id, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
