package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.exception.ErrorResponse;
import com.revocart.supportnotification.service.ReturnsService;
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

@Tag(name = "04 - Returns", description = "Manages Returns operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
public class ReturnsController {

    private final ReturnsService returnsService;

    public ReturnsController(ReturnsService returnsService) {
        this.returnsService = returnsService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Return created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_RETURN_METHOD or INVALID_RETURN_QUANTITY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND or ORDER_ITEM_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "RETURN_NOT_ALLOWED, RETURN_QUANTITY_EXCEEDED, RETURN_POLICY_NOT_FOUND, RETURN_WINDOW_EXPIRED, PARTIAL_RETURN_NOT_ALLOWED or FULL_RETURN_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "ORDER_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "ORDER_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create", description = "PURPOSE: Creates a return request. WHAT: Validates and stores the return. WHEN: When a buyer wants to return an item. AUTHORIZATION: Bearer token with the BUYER role.")
    @PostMapping("/api/v1/returns")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnsService.createReturn(UUID.fromString(jwt.getSubject()), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return requests returned."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own returns", description = "PURPOSE: Lists the caller's return requests. WHAT: Returns a page of returns. WHEN: When a buyer reviews returns. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/api/v1/returns")
    public ResponseEntity<Map<String, Object>> listOwn(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(returnsService.listOwn(UUID.fromString(jwt.getSubject()), page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own", description = "PURPOSE: Gets one of the caller's returns. WHAT: Checks ownership and loads the return. WHEN: When a buyer opens a return. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/api/v1/returns/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> getOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "RETURN_NOT_CANCELLABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own", description = "PURPOSE: Cancels one of the caller's returns. WHAT: Checks state and cancels the return. WHEN: When a buyer cancels a return. AUTHORIZATION: Bearer token with the BUYER role.")
    @PostMapping("/api/v1/returns/{id}/cancel")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> cancelOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.cancelOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Effective return policy returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnPolicyResponse.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_POLICY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Effective policy", description = "PURPOSE: Gets the effective return policy. WHAT: Finds the policy for a category and date. WHEN: When a client needs return terms. AUTHORIZATION: Requires a valid bearer token.")
    @GetMapping("/api/v1/return-policies/effective")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> effectivePolicy(
            @RequestParam UUID categoryId,
            @RequestParam(required = false) String date) {
        return ResponseEntity.ok(returnsService.getEffectivePolicy(categoryId, date));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return policies returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnPolicyResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List policies", description = "PURPOSE: Lists return policies. WHAT: Filters by category. WHEN: When staff reviews return policies. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/return-policies")
    public ResponseEntity<List<com.revocart.supportnotification.dto.response.ReturnPolicyResponse>> listPolicies(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(returnsService.listPolicies(categoryId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Return policy created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnPolicyResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_DATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Create policy", description = "PURPOSE: Creates a return policy. WHAT: Validates and stores the policy. WHEN: When staff adds a return policy. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/return-policies")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> createPolicy(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.ReturnPolicyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnsService.createPolicy(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return policy active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnPolicyResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_POLICY_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Set policy active", description = "PURPOSE: Activates or deactivates a return policy. WHAT: Updates the active flag. WHEN: When staff enables or disables a policy. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/return-policies/{id}/active")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnPolicyResponse> setPolicyActive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(returnsService.setPolicyActive(actor(jwt), id,
                Boolean.TRUE.equals(body.get("active"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return requests returned."),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "List admin returns", description = "PURPOSE: Lists returns for staff. WHAT: Filters by status and order. WHEN: When staff reviews returns. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/returns")
    public ResponseEntity<Map<String, Object>> listAdmin(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(returnsService.listAdmin(status, orderId, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Get admin", description = "PURPOSE: Gets one return for staff. WHAT: Loads full return details. WHEN: When staff opens a return. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/api/v1/admin/returns/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> getAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.getAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pickup scheduled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_RETURN_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Schedule pickup", description = "PURPOSE: Schedules a return pickup. WHAT: Validates and stores pickup details. WHEN: When staff arranges item pickup. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/returns/{id}/pickup")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> schedulePickup(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.SchedulePickupRequest request) {
        return ResponseEntity.ok(returnsService.schedulePickup(actor(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return marked received.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_RETURN_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Mark received", description = "PURPOSE: Marks a return item as received. WHAT: Updates the return status to received. WHEN: When staff receives the returned item. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/returns/{id}/received")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> markReceived(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        String note = body == null || body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(returnsService.markReceived(actor(jwt), id, note));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return inspected.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INSPECTION_OUTCOME.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_RETURN_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Inspect", description = "PURPOSE: Records a return inspection. WHAT: Validates and stores inspection results. WHEN: When staff inspects the returned item. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/returns/{id}/inspections")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> inspect(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.InspectionRequest request) {
        return ResponseEntity.ok(returnsService.inspect(actor(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return decision recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_RETURN_DECISION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_RETURN_TRANSITION, INSPECTION_REQUIRED or REFUND_ALREADY_COMPLETED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Decide", description = "PURPOSE: Records a return decision. WHAT: Validates and applies the decision. WHEN: When staff approves or rejects a return. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/returns/{id}/decision")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> decide(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.DecisionRequest request) {
        return ResponseEntity.ok(returnsService.decide(actor(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Return refund processed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.ReturnDetail.class))),
            @ApiResponse(responseCode = "404", description = "RETURN_NOT_FOUND or PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "REFUND_NOT_READY, REFUND_NOT_FOUND or REFUND_CONFLICT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "REFUND_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
    @Operation(summary = "Process refund", description = "PURPOSE: Processes a return refund. WHAT: Requests a refund from the payment service and updates the return. WHEN: When staff refunds a returned item. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/api/v1/admin/returns/{id}/refund")
    public ResponseEntity<com.revocart.supportnotification.dto.response.ReturnDetail> processRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(returnsService.processRefund(actor(jwt), id));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
