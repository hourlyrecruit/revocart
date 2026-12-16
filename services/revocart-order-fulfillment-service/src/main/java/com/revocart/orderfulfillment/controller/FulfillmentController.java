package com.revocart.orderfulfillment.controller;

import com.revocart.orderfulfillment.service.FulfillmentService;
import com.revocart.orderfulfillment.service.InvoiceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class FulfillmentController {

    private final FulfillmentService fulfillmentService;
    private final InvoiceService invoiceService;

    public FulfillmentController(FulfillmentService fulfillmentService, InvoiceService invoiceService) {
        this.fulfillmentService = fulfillmentService;
        this.invoiceService = invoiceService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/orders/{orderId}/shipments")
    public ResponseEntity<List<FulfillmentService.ShipmentResponse>> ownShipments(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listOwnShipments(actor(jwt), orderId));
    }

    @PreAuthorize("hasRole('BUYER')")
    @PostMapping("/api/v1/orders/{orderId}/cancel-items")
    public ResponseEntity<FulfillmentService.CancellationResponse> cancelItemsOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody FulfillmentService.CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "BUYER", actor(jwt), orderId, request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @GetMapping("/api/v1/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceService.InvoiceResponse> ownInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getBuyerInvoice(actor(jwt), orderId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<List<FulfillmentService.ShipmentResponse>> adminShipments(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listAdminShipments(orderId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<FulfillmentService.ShipmentResponse> createShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody FulfillmentService.CreateShipmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(fulfillmentService.createShipment(actor(jwt), orderId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/orders/shipments/{shipmentId}/status")
    public ResponseEntity<FulfillmentService.ShipmentResponse> updateShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID shipmentId,
            @RequestBody FulfillmentService.UpdateShipmentRequest request) {
        return ResponseEntity.ok(fulfillmentService.updateShipment(actor(jwt), shipmentId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/orders/{orderId}/cancellations")
    public ResponseEntity<List<FulfillmentService.CancellationResponse>> cancellations(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listCancellations(orderId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/orders/{orderId}/cancel-items")
    public ResponseEntity<FulfillmentService.CancellationResponse> cancelItemsAdmin(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody FulfillmentService.CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "ADMIN", null, orderId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/orders/cancellations/{cancellationId}/refund")
    public ResponseEntity<FulfillmentService.CancellationResponse> retryRefund(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID cancellationId) {
        return ResponseEntity.ok(fulfillmentService.retryRefund(actor(jwt), cancellationId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceService.InvoiceResponse> issueInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueInvoice(actor(jwt), orderId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceService.InvoiceResponse> adminInvoice(@PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getInvoiceByOrder(orderId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/invoices")
    public ResponseEntity<Map<String, Object>> listInvoices(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(invoiceService.listInvoices(status, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/invoices/{invoiceId}")
    public ResponseEntity<InvoiceService.InvoiceResponse> getInvoice(@PathVariable UUID invoiceId) {
        return ResponseEntity.ok(invoiceService.getInvoice(invoiceId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/cancel")
    public ResponseEntity<InvoiceService.InvoiceResponse> cancelInvoice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(invoiceService.cancelInvoice(actor(jwt), invoiceId,
                body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/credit-notes")
    public ResponseEntity<Map<String, Object>> creditNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody InvoiceService.NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueCreditNote(actor(jwt), invoiceId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/debit-notes")
    public ResponseEntity<Map<String, Object>> debitNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody InvoiceService.NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueDebitNote(actor(jwt), invoiceId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/gst/reports/summary")
    public ResponseEntity<Map<String, Object>> gstReport(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(invoiceService.gstReport(from, to));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
