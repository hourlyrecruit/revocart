package com.revocart.orderfulfillment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.exception.ApiException;
import com.revocart.orderfulfillment.service.InvoiceService;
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

@Tag(name = "03 - Internal Gst Report", description = "Manages Internal Gst Report operations for this service.")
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
