package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.StoreResponse;

import com.revocart.operations.service.StoreService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "04 - Admin Store", description = "Manages Admin Store operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/stores")
@PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
public class AdminStoreController {

    private final StoreService storeService;

    public AdminStoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<List<StoreResponse>> list() {
        return ResponseEntity.ok(storeService.listAll());
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<StoreResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(storeService.get(id));
    }

    @Operation(summary = "Create")
    @PostMapping
    public ResponseEntity<StoreResponse> create(@RequestBody StoreRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(storeService.create(request));
    }

    @Operation(summary = "Update")
    @PutMapping("/{id}")
    public ResponseEntity<StoreResponse> update(@PathVariable UUID id,
                                                             @RequestBody StoreRequest request) {
        return ResponseEntity.ok(storeService.update(id, request));
    }
}
