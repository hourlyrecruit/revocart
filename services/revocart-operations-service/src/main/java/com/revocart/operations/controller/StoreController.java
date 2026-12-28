package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.StoreService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "12 - Store", description = "Manages public store lookup and appointment slots.")
@RestController
@RequestMapping("/api/v1/stores")
public class StoreController {

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active stores returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = StoreResponse.class))))
    })
    @Operation(summary = "List active stores",
            description = """
                    PURPOSE:
                    Returns active stores.

                    WHAT THIS API DOES:
                    Lists active stores, optionally filtered by city.

                    WHEN TO USE:
                    Use when finding a store for a visit or repair.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping
    public ResponseEntity<List<StoreResponse>> list(@RequestParam(required = false) String city) {
        return ResponseEntity.ok(storeService.listActive(city));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StoreResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get store",
            description = """
                    PURPOSE:
                    Returns one store by ID.

                    WHAT THIS API DOES:
                    Loads the store details.

                    WHEN TO USE:
                    Use when showing a store page.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<StoreResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(storeService.get(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Slots returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SlotResponse.class)))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get store slots",
            description = """
                    PURPOSE:
                    Returns appointment slots for a store on a date.

                    WHAT THIS API DOES:
                    Lists available slots for the supplied date.

                    WHEN TO USE:
                    Use when booking a store visit.

                    AUTHORIZATION:
                    Public endpoint.
                    """)
    @GetMapping("/{id}/slots")
    public ResponseEntity<List<SlotResponse>> slots(
            @PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(storeService.slots(id, date));
    }
}