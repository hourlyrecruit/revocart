package com.revocart.orderfulfillment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.exception.ApiException;
import com.revocart.orderfulfillment.exception.ErrorResponse;
import com.revocart.orderfulfillment.service.InvoiceService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@Tag(name = "03 - Internal Gst Report", description = "Manages internal GST report generation.")
@RestController
@RequestMapping("/internal/v1/gst")
public class InternalGstReportController {

    private final InvoiceService invoiceService;
    private final String internalToken;

    public InternalGstReportController(InvoiceService invoiceService,
                                       @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.invoiceService = invoiceService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST report returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get GST report summary",
            description = """
                    PURPOSE:
                    Returns a GST report summary for internal callers.

                    WHAT THIS API DOES:
                    Aggregates invoice tax data for the supplied date range.

                    WHEN TO USE:
                    Use from internal reporting services.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/reports/summary")
    public ResponseEntity<Map<String, Object>> summary(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        verify(token);
        return ResponseEntity.ok(invoiceService.gstReport(from, to));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}