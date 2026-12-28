package com.revocart.orderfulfillment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.dto.request.CancelItemsRequest;
import com.revocart.orderfulfillment.dto.request.CreateShipmentRequest;
import com.revocart.orderfulfillment.dto.request.NoteRequest;
import com.revocart.orderfulfillment.dto.request.UpdateShipmentRequest;
import com.revocart.orderfulfillment.dto.response.CancellationResponse;
import com.revocart.orderfulfillment.dto.response.InvoiceResponse;
import com.revocart.orderfulfillment.dto.response.ShipmentResponse;
import com.revocart.orderfulfillment.exception.ErrorResponse;
import com.revocart.orderfulfillment.service.FulfillmentService;
import com.revocart.orderfulfillment.service.InvoiceService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "02 - Fulfillment", description = "Manages shipments, cancellations, refunds, invoices, credit notes, and GST reports.")
@SecurityRequirement(name = "bearerAuth")
@RestController
public class FulfillmentController {

    private final FulfillmentService fulfillmentService;
    private final InvoiceService invoiceService;

    public FulfillmentController(FulfillmentService fulfillmentService, InvoiceService invoiceService) {
        this.fulfillmentService = fulfillmentService;
        this.invoiceService = invoiceService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipments returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShipmentResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own shipments",
            description = """
                    PURPOSE:
                    Returns shipments for the authenticated buyer's order.

                    WHAT THIS API DOES:
                    Loads shipments for the specified order after ownership checks.

                    WHEN TO USE:
                    Use when a buyer tracks an order.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/api/v1/orders/{orderId}/shipments")
    public ResponseEntity<List<ShipmentResponse>> ownShipments(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listOwnShipments(actor(jwt), orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Items cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CancellationResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION, SHIPMENT_QUANTITY_EXCEEDED or REFUND_PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "REFUND_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own order items",
            description = """
                    PURPOSE:
                    Cancels selected items in the authenticated buyer's order.

                    WHAT THIS API DOES:
                    Validates the cancellation request, updates the order, and starts refund handling when needed.

                    WHEN TO USE:
                    Use when a buyer cancels part of an order.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/api/v1/orders/{orderId}/cancel-items")
    public ResponseEntity<CancellationResponse> cancelItemsOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "BUYER", actor(jwt), orderId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InvoiceResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND or ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own invoice",
            description = """
                    PURPOSE:
                    Returns the invoice for the authenticated buyer's order.

                    WHAT THIS API DOES:
                    Loads the invoice after ownership checks.

                    WHEN TO USE:
                    Use when a buyer downloads or views an invoice.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/api/v1/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceResponse> ownInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getBuyerInvoice(actor(jwt), orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipments returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ShipmentResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "List admin shipments",
            description = """
                    PURPOSE:
                    Returns shipments for an order in administration.

                    WHAT THIS API DOES:
                    Loads shipments for the specified order.

                    WHEN TO USE:
                    Use when reviewing order fulfillment.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<List<ShipmentResponse>> adminShipments(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listAdminShipments(orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Shipment created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ShipmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION, SHIPPING_CHARGE_CONFLICT or SHIPMENT_QUANTITY_EXCEEDED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Create shipment",
            description = """
                    PURPOSE:
                    Creates a shipment for an order.

                    WHAT THIS API DOES:
                    Validates shipment items and charges, then creates the shipment.

                    WHEN TO USE:
                    Use when an order is ready to ship.

                    IMPORTANT BUSINESS RULES:
                    - Shipment quantities must not exceed ordered quantities.
                    - Shipping charges must match the order data.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/orders/{orderId}/shipments")
    public ResponseEntity<ShipmentResponse> createShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody CreateShipmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(fulfillmentService.createShipment(actor(jwt), orderId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Shipment updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ShipmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_SHIPMENT_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SHIPMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_SHIPMENT_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Update shipment status",
            description = """
                    PURPOSE:
                    Updates a shipment's status.

                    WHAT THIS API DOES:
                    Validates the requested status transition and updates the shipment.

                    WHEN TO USE:
                    Use when shipment progress changes.

                    IMPORTANT BUSINESS RULES:
                    - Only allowed shipment transitions are accepted.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/orders/shipments/{shipmentId}/status")
    public ResponseEntity<ShipmentResponse> updateShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID shipmentId,
            @RequestBody UpdateShipmentRequest request) {
        return ResponseEntity.ok(fulfillmentService.updateShipment(actor(jwt), shipmentId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cancellations returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = CancellationResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "List cancellations",
            description = """
                    PURPOSE:
                    Returns cancellations for an order.

                    WHAT THIS API DOES:
                    Loads cancellation records for the specified order.

                    WHEN TO USE:
                    Use when reviewing cancelled items or refund state.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/api/v1/admin/orders/{orderId}/cancellations")
    public ResponseEntity<List<CancellationResponse>> cancellations(@PathVariable UUID orderId) {
        return ResponseEntity.ok(fulfillmentService.listCancellations(orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Items cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CancellationResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION, SHIPMENT_QUANTITY_EXCEEDED or REFUND_PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "REFUND_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Cancel items as admin",
            description = """
                    PURPOSE:
                    Cancels selected items in an order for administration.

                    WHAT THIS API DOES:
                    Validates the cancellation request, updates the order, and starts refund handling when needed.

                    WHEN TO USE:
                    Use when an administrator cancels items.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/orders/{orderId}/cancel-items")
    public ResponseEntity<CancellationResponse> cancelItemsAdmin(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId,
            @RequestBody CancelItemsRequest request) {
        return ResponseEntity.ok(fulfillmentService.cancelItems(actor(jwt), "ADMIN", null, orderId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund retried.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CancellationResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CANCELLATION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "REFUND_PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "REFUND_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Retry refund",
            description = """
                    PURPOSE:
                    Retries refund processing for a cancellation.

                    WHAT THIS API DOES:
                    Calls the payment service to retry the refund and updates the cancellation.

                    WHEN TO USE:
                    Use when a previous refund attempt did not complete.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/orders/cancellations/{cancellationId}/refund")
    public ResponseEntity<CancellationResponse> retryRefund(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID cancellationId) {
        return ResponseEntity.ok(fulfillmentService.retryRefund(actor(jwt), cancellationId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Invoice issued.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InvoiceResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVOICE_ALREADY_EXISTS, INVOICE_NOT_ALLOWED, INVOICE_ITEMS_MISSING, HSN_MISSING or GST_CONFIGURATION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "PRICING_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PRICING_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Issue invoice",
            description = """
                    PURPOSE:
                    Issues an invoice for an order.

                    WHAT THIS API DOES:
                    Validates the order and GST data, then creates the invoice.

                    WHEN TO USE:
                    Use when an order needs an invoice.

                    IMPORTANT BUSINESS RULES:
                    - One invoice can be issued for an eligible order.
                    - HSN and GST configuration must be available.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceResponse> issueInvoice(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueInvoice(actor(jwt), orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InvoiceResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Get order invoice",
            description = """
                    PURPOSE:
                    Returns the invoice for an order in administration.

                    WHAT THIS API DOES:
                    Loads the order invoice.

                    WHEN TO USE:
                    Use when reviewing an order invoice.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/api/v1/admin/orders/{orderId}/invoice")
    public ResponseEntity<InvoiceResponse> adminInvoice(@PathVariable UUID orderId) {
        return ResponseEntity.ok(invoiceService.getInvoiceByOrder(orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "List invoices",
            description = """
                    PURPOSE:
                    Returns a page of invoices.

                    WHAT THIS API DOES:
                    Filters invoices by status and paginates the result.

                    WHEN TO USE:
                    Use when reviewing invoices in administration.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/api/v1/admin/invoices")
    public ResponseEntity<Map<String, Object>> listInvoices(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(invoiceService.listInvoices(status, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InvoiceResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Get invoice",
            description = """
                    PURPOSE:
                    Returns one invoice by ID.

                    WHAT THIS API DOES:
                    Loads the invoice details.

                    WHEN TO USE:
                    Use when opening an invoice record.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/api/v1/admin/invoices/{invoiceId}")
    public ResponseEntity<InvoiceResponse> getInvoice(@PathVariable UUID invoiceId) {
        return ResponseEntity.ok(invoiceService.getInvoice(invoiceId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invoice cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InvoiceResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVOICE_NOT_ACTIVE or INVOICE_HAS_NOTES.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Cancel invoice",
            description = """
                    PURPOSE:
                    Cancels an active invoice.

                    WHAT THIS API DOES:
                    Validates the cancellation reason and marks the invoice cancelled.

                    WHEN TO USE:
                    Use when an invoice must be cancelled.

                    IMPORTANT BUSINESS RULES:
                    - A cancellation reason is required.
                    - Invoices with notes cannot be cancelled.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/cancel")
    public ResponseEntity<InvoiceResponse> cancelInvoice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(invoiceService.cancelInvoice(actor(jwt), invoiceId,
                body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Credit note issued.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVOICE_NOT_ACTIVE or CREDIT_NOTE_EXCEEDS_INVOICE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Issue credit note",
            description = """
                    PURPOSE:
                    Issues a credit note for an invoice.

                    WHAT THIS API DOES:
                    Validates the note request and creates the credit note.

                    WHEN TO USE:
                    Use for returns or invoice adjustments.

                    IMPORTANT BUSINESS RULES:
                    - The invoice must be active.
                    - The credit note cannot exceed the invoice amount.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/credit-notes")
    public ResponseEntity<Map<String, Object>> creditNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueCreditNote(actor(jwt), invoiceId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Debit note issued.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVOICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVOICE_NOT_ACTIVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Issue debit note",
            description = """
                    PURPOSE:
                    Issues a debit note for an invoice.

                    WHAT THIS API DOES:
                    Validates the note request and creates the debit note.

                    WHEN TO USE:
                    Use for invoice adjustments.

                    IMPORTANT BUSINESS RULES:
                    - The invoice must be active.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/api/v1/admin/invoices/{invoiceId}/debit-notes")
    public ResponseEntity<Map<String, Object>> debitNote(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID invoiceId,
            @RequestBody NoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.issueDebitNote(actor(jwt), invoiceId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "GST report returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
    @Operation(summary = "Get GST report summary",
            description = """
                    PURPOSE:
                    Returns a GST report summary.

                    WHAT THIS API DOES:
                    Aggregates invoice tax data for the supplied date range.

                    WHEN TO USE:
                    Use for tax reporting.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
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