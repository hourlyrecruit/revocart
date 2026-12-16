package com.revocart.operations.controller;

import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;

import com.revocart.operations.exception.ApiException;
import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.service.StoreService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/internal/v1")
public class InternalAppointmentController {

    private final AppointmentService appointmentService;
    private final StoreService storeService;
    private final String internalToken;

    public InternalAppointmentController(AppointmentService appointmentService,
                                         StoreService storeService,
                                         @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.appointmentService = appointmentService;
        this.storeService = storeService;
        this.internalToken = internalToken;
    }

    @PostMapping("/appointments")
    public ResponseEntity<AppointmentResponse> upsert(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody UpsertAppointmentRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(appointmentService.upsertInternal(request));
    }

    @GetMapping("/appointments/by-request/{sellingRequestId}")
    public ResponseEntity<AppointmentResponse> byRequest(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID sellingRequestId) {
        verify(token);
        return ResponseEntity.of(java.util.Optional.ofNullable(
                appointmentService.getByRequestInternal(sellingRequestId)));
    }

    @GetMapping("/appointments/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(appointmentService.stats());
    }

    @GetMapping("/stores/{id}")
    public ResponseEntity<StoreResponse> store(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(storeService.get(id));
    }

    @GetMapping("/stores/{id}/slots")
    public ResponseEntity<List<SlotResponse>> slots(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestParam LocalDate date) {
        verify(token);
        return ResponseEntity.ok(storeService.slots(id, date));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
