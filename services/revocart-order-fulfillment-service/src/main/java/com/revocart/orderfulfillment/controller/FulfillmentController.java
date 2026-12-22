package com.revocart.orderfulfillment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "02 - Fulfillment", description = "Manages Fulfillment operations for this service.")
@RestController
public class FulfillmentController {

    private final FulfillmentService fulfillmentService;
    private final InvoiceService invoiceService;

    public FulfillmentController(FulfillmentService fulfillmentService, InvoiceService invoiceService) {
        this.fulfillmentService = fulfillmentService;
        this.invoiceService = invoiceService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Own shipments")
    @GetMapping("/api/v1/orders/{orderId}/shipments")
    public ResponseEntity<List<com.revocart.orderfulfillment.dto.response.ShipmentResponse>> ownShipments(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listOwnShipments(actor(jwt), orderId));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel items own")
    @PostMapping("/api/v1/orders/{orderId}/cancel-items")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.CancellationResponse> cancelItemsOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody com.revocart.orderfulfillment.dto.request.CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "BUYER", actor(jwt), orderId, request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Own invoice")
    @GetMapping("/api/v1/orders/{orderId}/invoice")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.InvoiceResponse> ownInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getBuyerInvoice(actor(jwt), orderId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Admin shipments")
    @GetMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<List<com.revocart.orderfulfillment.dto.response.ShipmentResponse>> adminShipments(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listAdminShipments(orderId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Create shipment")
    @PostMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.ShipmentResponse> createShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody com.revocart.orderfulfillment.dto.request.CreateShipmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(fulfillmentService.createShipment(actor(jwt), orderId, request));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Update shipment")
    @PostMapping("/api/v1/admin/orders/shipments/{shipmentId}/status")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.ShipmentResponse> updateShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID shipmentId,
            @RequestBody com.revocart.orderfulfillment.dto.request.UpdateShipmentRequest request) {
        return ResponseEntity.ok(fulfillmentService.updateShipment(actor(jwt), shipmentId, request));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Cancellations")
    @GetMapping("/api/v1/admin/orders/{orderId}/cancellations")
    public ResponseEntity<List<com.revocart.orderfulfillment.dto.response.CancellationResponse>> cancellations(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listCancellations(orderId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Cancel items admin")
    @PostMapping("/api/v1/admin/orders/{orderId}/cancel-items")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.CancellationResponse> cancelItemsAdmin(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody com.revocart.orderfulfillment.dto.request.CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "ADMIN", null, orderId, request));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Retry refund")
    @PostMapping("/api/v1/admin/orders/cancellations/{cancellationId}/refund")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.CancellationResponse> retryRefund(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID cancellationId) {
        return ResponseEntity.ok(fulfillmentService.retryRefund(actor(jwt), cancellationId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Issue invoice")
    @PostMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.InvoiceResponse> issueInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueInvoice(actor(jwt), orderId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Admin invoice")
    @GetMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.InvoiceResponse> adminInvoice(@PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getInvoiceByOrder(orderId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @GetMapping("/api/v1/admin/invoices")
    public ResponseEntity<Map<String, Object>> listInvoices(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(invoiceService.listInvoices(status, page, size));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Get invoice")
    @GetMapping("/api/v1/admin/invoices/{invoiceId}")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.InvoiceResponse> getInvoice(@PathVariable UUID invoiceId) {
        return ResponseEntity.ok(invoiceService.getInvoice(invoiceId));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Cancel invoice")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/cancel")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.InvoiceResponse> cancelInvoice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(invoiceService.cancelInvoice(actor(jwt), invoiceId,
                body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason"))));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/credit-notes")
    public ResponseEntity<Map<String, Object>> creditNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody com.revocart.orderfulfillment.dto.request.NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueCreditNote(actor(jwt), invoiceId, request));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/debit-notes")
    public ResponseEntity<Map<String, Object>> debitNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody com.revocart.orderfulfillment.dto.request.NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueDebitNote(actor(jwt), invoiceId, request));
    }

    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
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
