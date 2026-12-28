package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.StoreRequest;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.StoreService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "04 - Admin Store", description = "Manages store administration.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/stores")
@PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
public class AdminStoreController {

    private final StoreService storeService;

    public AdminStoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stores returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = StoreResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List stores",
            description = """
                    PURPOSE:
                    Returns all stores for administration.

                    WHAT THIS API DOES:
                    Lists active and inactive stores.

                    WHEN TO USE:
                    Use when reviewing store locations.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
    @GetMapping
    public ResponseEntity<List<StoreResponse>> list() {
        return ResponseEntity.ok(storeService.listAll());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StoreResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get store",
            description = """
                    PURPOSE:
                    Returns one store by ID.

                    WHAT THIS API DOES:
                    Loads the store details.

                    WHEN TO USE:
                    Use when opening a store record.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<StoreResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(storeService.get(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Store created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StoreResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create store",
            description = """
                    PURPOSE:
                    Creates a store.

                    WHAT THIS API DOES:
                    Validates and stores the store details.

                    WHEN TO USE:
                    Use when adding a store location.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
    @PostMapping
    public ResponseEntity<StoreResponse> create(@RequestBody StoreRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(storeService.create(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StoreResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update store",
            description = """
                    PURPOSE:
                    Updates a store.

                    WHAT THIS API DOES:
                    Validates and updates the store details.

                    WHEN TO USE:
                    Use when editing a store location.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
    @PutMapping("/{id}")
    public ResponseEntity<StoreResponse> update(@PathVariable UUID id,
                                                @RequestBody StoreRequest request) {
        return ResponseEntity.ok(storeService.update(id, request));
    }
}