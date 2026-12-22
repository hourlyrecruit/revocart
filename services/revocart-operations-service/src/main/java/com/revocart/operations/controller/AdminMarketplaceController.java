package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.client.PricingInternalClient;
import com.revocart.operations.dto.response.RepairBookingResponse;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.service.RepairService;
import com.revocart.operations.service.StoreService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Tag(name = "02 - Admin Marketplace", description = "Manages Admin Marketplace operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/marketplace")
@PreAuthorize("hasRole('ADMIN')")
public class AdminMarketplaceController {

    private final RepairService repairService;
    private final StoreService storeService;
    private final PricingInternalClient pricingClient;

    public AdminMarketplaceController(RepairService repairService,
                                      StoreService storeService,
                                      PricingInternalClient pricingClient) {
        this.repairService = repairService;
        this.storeService = storeService;
        this.pricingClient = pricingClient;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> adminData() {
        Map<String, Object> data = new HashMap<>();
        data.put("repairs", repairService.listAll());
        data.put("stores", storeService.listAll().stream().map(this::storeRow).toList());
        data.put("offers", pricingClient.listOffers());
        return ResponseEntity.ok(data);
    }

    @Operation(summary = "Advance repair")
    @PostMapping("/repairs/{id}")
    public ResponseEntity<RepairBookingResponse> advanceRepair(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.ok(repairService.updateStatus(id, action(body)));
    }

    @PostMapping("/stores/{id}")
    public ResponseEntity<Map<String, Object>> updateStore(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean active = switch (String.valueOf(action(body))) {
            case "APPROVED" -> true;
            case "REJECTED", "INACTIVE" -> false;
            default -> throw invalid("STORE_INVALID_ACTION", "Unsupported store action.");
        };
        return ResponseEntity.ok(storeRow(storeService.setActive(id, active)));
    }

    @PostMapping("/offers/{id}")
    public ResponseEntity<Map<String, Object>> updateOffer(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean active = switch (String.valueOf(action(body))) {
            case "ACTIVE" -> true;
            case "INACTIVE" -> false;
            default -> throw invalid("OFFER_INVALID_ACTION", "Unsupported offer action.");
        };
        return ResponseEntity.ok(pricingClient.setOfferActive(id, active));
    }

    private String action(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object value = body.getOrDefault("action", body.get("status"));
        return value == null ? null : String.valueOf(value);
    }

    private Map<String, Object> storeRow(StoreResponse store) {
        String address = Stream.of(store.addressLine1(), store.addressLine2(), store.city(), store.pincode())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(", "));
        Map<String, Object> row = new HashMap<>();
        row.put("id", store.id());
        row.put("name", store.name());
        row.put("address", address);
        row.put("city", store.city());
        row.put("email", store.email());
        row.put("phone", store.phone());
        row.put("status", store.active() ? "APPROVED" : "INACTIVE");
        return row;
    }

    private ApiException invalid(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}