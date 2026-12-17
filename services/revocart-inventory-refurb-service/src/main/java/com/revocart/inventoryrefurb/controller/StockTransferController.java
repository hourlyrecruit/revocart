package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;
import com.revocart.inventoryrefurb.service.StockTransferService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/transfers")
@Tag(
        name = "Stock Transfer Management",
        description = "APIs for transferring inventory between warehouse locations"
)
public class StockTransferController {

    private final StockTransferService stockTransferService;

    public StockTransferController(
            StockTransferService stockTransferService) {
        this.stockTransferService = stockTransferService;
    }

    @PostMapping
    @Operation(
            summary = "Transfer stock between locations",
            description = "Transfers available inventory from a source location to a destination location"
    )
    public ResponseEntity<StockTransferResponse> transferStock(
            @Valid @RequestBody StockTransferRequest request) {

        StockTransferResponse response =
                stockTransferService.transferStock(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}