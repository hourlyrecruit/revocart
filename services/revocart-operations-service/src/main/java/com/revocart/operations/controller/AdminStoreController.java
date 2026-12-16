package com.revocart.operations.controller;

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

@RestController
@RequestMapping("/api/v1/admin/stores")
@PreAuthorize("hasRole('ADMIN')")
public class AdminStoreController {

    private final StoreService storeService;

    public AdminStoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @GetMapping
    public ResponseEntity<List<StoreService.StoreResponse>> list() {
        return ResponseEntity.ok(storeService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<StoreService.StoreResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(storeService.get(id));
    }

    @PostMapping
    public ResponseEntity<StoreService.StoreResponse> create(@RequestBody StoreService.StoreRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(storeService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<StoreService.StoreResponse> update(@PathVariable UUID id,
                                                             @RequestBody StoreService.StoreRequest request) {
        return ResponseEntity.ok(storeService.update(id, request));
    }
}
